package dev.stevanoac.commando;

import dev.stevanoac.commando.adapter.ArgumentAdapter;
import dev.stevanoac.commando.annotation.Command;
import dev.stevanoac.commando.annotation.Optional;
import dev.stevanoac.commando.argument.CommandArgs;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.logging.Logger;

import static dev.stevanoac.commando.TestServer.player;
import static org.junit.Assert.*;

public class RegistrationTest {

    private static final List<String> calls = new ArrayList<>();

    private final TestServer server = new TestServer();
    private final Logger logger = Logger.getLogger("test-plugin");
    private final List<String> logged = new ArrayList<>();

    @Before
    public void captureLog() {
        logger.setFilter(record -> {
            logged.add(record.getLevel() + " " + record.getMessage());
            return false;
        });
    }

    @After
    public void releaseLog() {
        logger.setFilter(null);
    }

    private void assertRuns(String commandLine, String expectedCall) {
        calls.clear();
        List<String> messages = server.run(player(), commandLine);
        assertEquals("/" + commandLine + " sent " + messages, Collections.singletonList(expectedCall), calls);
    }

    private void assertRejected(Object instance, String... expectedInMessage) {
        try {
            server.commando.register(instance);
        } catch (IllegalArgumentException e) {
            for (String expected : expectedInMessage) {
                assertTrue("'" + expected + "' missing from: " + e.getMessage(), e.getMessage().contains(expected));
            }
            return;
        }
        fail(instance.getClass().getSimpleName() + " was registered");
    }

    // --- 11. Duplicate routes ---

    public static class Give {
        @Command(name = "gm give", aliases = "g")
        public void give(CommandSender sender) {
            calls.add("give");
        }
    }

    public static class OtherGive {
        @Command(name = "GM Give")
        public void otherGive(CommandSender sender) {
        }
    }

    public static class ShortG {
        @Command(name = "gm g")
        public void shortG(CommandSender sender) {
            calls.add("g");
        }
    }

    public static class BelowAlias {
        @Command(name = "gm g all")
        public void all(CommandSender sender) {
        }
    }

    @Test
    public void duplicateRouteNamesBothMethods() {
        server.commando.register(new Give());
        assertRejected(new OtherGive(), "Give.give", "OtherGive.otherGive");
        assertRuns("gm give", "give");
    }

    @Test
    public void routeCannotReuseAnAlias() {
        server.commando.register(new Give());
        assertRejected(new ShortG(), "Give.give", "ShortG.shortG");
        assertRejected(new BelowAlias(), "Give.give", "BelowAlias.all");
        assertRuns("gm give", "give");
        assertRuns("gm g", "give");
    }

    @Test
    public void aliasCannotReplaceARoute() {
        server.commando.register(new ShortG());
        assertRejected(new Give(), "Give.give", "ShortG.shortG");
        assertRuns("gm g", "g");
    }

    public interface Action<T> {
        void run(T sender);
    }

    public static class GenericCommand implements Action<Player> {
        @Override
        @Command(name = "generic")
        public void run(Player sender) {
            calls.add("generic");
        }
    }

    @Test
    public void compilerGeneratedBridgeMethodsAreNotDuplicates() {
        server.commando.register(new GenericCommand());
        assertRuns("generic", "generic");
    }

    // --- 12. Bad signatures ---

    public static class FloatParameter {
        @Command(name = "bad")
        public void speed(CommandSender sender, float speed) {
        }
    }

    public static class OfflinePlayerParameter {
        @Command(name = "bad")
        public void seen(CommandSender sender, OfflinePlayer target) {
        }
    }

    public static class RequiredAfterOptional {
        @Command(name = "bad")
        public void page(CommandSender sender, @Optional Integer page, String name) {
        }
    }

    public static class ArrayNotLast {
        @Command(name = "bad")
        public void say(CommandSender sender, String[] words, String last) {
        }
    }

    @Test
    public void badSignaturesFailAtRegistration() {
        assertRejected(new FloatParameter(), "FloatParameter.speed", "float");
        assertRejected(new OfflinePlayerParameter(), "OfflinePlayerParameter.seen", "org.bukkit.OfflinePlayer");
        assertRejected(new RequiredAfterOptional(), "RequiredAfterOptional.page", "@Optional", "java.lang.String");
        assertRejected(new ArrayNotLast(), "ArrayNotLast.say", "String[]");
        assertNull(server.commandMap.getCommand("bad"));
    }

    public static class ValidTrailing {
        @Command(name = "list")
        public void list(CommandSender sender, @Optional Integer page, String[] filters) {
            calls.add("list " + page + " " + Arrays.toString(filters));
        }
    }

    @Test
    public void arrayMayFollowAnOptionalParameter() {
        server.commando.register(new ValidTrailing());
        assertRuns("list", "list null []");
        assertRuns("list 2 a b", "list 2 [a, b]");
    }

    // --- 13. CommandArgs after the sender ---

    public static class ArgsAfterSender {
        @Command(name = "raw")
        public void raw(CommandSender sender, CommandArgs args) {
            calls.add("raw " + args.joinArgs(0));
        }

        @Command(name = "mixed")
        public void mixed(Player sender, int amount, CommandArgs args) {
            calls.add("mixed " + amount + " of " + args.joinArgs(0));
        }
    }

    @Test
    public void commandArgsWorksAfterTheSender() {
        server.commando.register(new ArgsAfterSender());
        assertRuns("raw", "raw ");
        assertRuns("raw a b", "raw a b");
        assertRuns("mixed 3 b", "mixed 3 of 3 b");
    }

    // --- 14. Parent type adapters ---

    public static class Animal {
    }

    public static class Dog extends Animal {
    }

    public static class AnimalAdapter implements ArgumentAdapter<Animal> {
        @Override
        public Animal parse(CommandSender sender, String input) {
            return new Animal();
        }

        @Override
        public List<String> suggest(CommandSender sender, String currentInput) {
            return Collections.emptyList();
        }
    }

    public static class DogParameter {
        @Command(name = "bad")
        public void pet(CommandSender sender, Dog dog) {
        }
    }

    @Test
    public void parentTypeAdapterIsNotUsedForSubtypes() {
        server.commando.registerAdapter(Animal.class, new AnimalAdapter());
        assertNotNull(server.commando.getAdapter(Animal.class));
        assertNull(server.commando.getAdapter(Dog.class));
        assertRejected(new DogParameter(), "DogParameter.pet", "Dog");
    }

    // --- 15. Unregistering ---

    public static class NewGm {
        @Command(name = "gm new")
        public void fresh(CommandSender sender) {
            calls.add("new");
        }
    }

    @Test
    public void unregisterForgetsOldSubcommands() {
        server.commando.register(new Give());
        server.commando.unregister("GM");
        assertNull(server.commandMap.getCommand("gm"));
        assertNull(server.commandMap.getCommand("testplugin:gm"));

        server.commando.register(new NewGm());
        assertRuns("gm new", "new");
        calls.clear();
        server.run(player(), "gm give");
        assertEquals(Collections.emptyList(), calls);
    }

    // --- 16. Other plugins' commands ---

    private static class OtherCommand extends org.bukkit.command.Command {
        OtherCommand(String name, String... aliases) {
            super(name, "", "", new ArrayList<>(Arrays.asList(aliases)));
        }

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            calls.add("other");
            return true;
        }
    }

    public static class Heal {
        @Command(name = "heal", aliases = {"h", "cure"})
        public void heal(CommandSender sender) {
            calls.add("heal");
        }
    }

    @Test
    public void otherPluginsCommandIsLeftAloneWithAWarning() {
        server.commandMap.register("other", new OtherCommand("heal"));
        server.commando.register(new Heal());

        assertRuns("heal", "other");
        assertRuns("testplugin:heal", "heal");
        assertRuns("cure", "heal");
        assertEquals(logged.toString(), 1, logged.size());
        assertTrue(logged.get(0), logged.get(0).startsWith("WARNING") && logged.get(0).contains("/testplugin:heal"));

        server.commando.unregister("heal");
        assertRuns("heal", "other");
        assertNull(server.commandMap.getCommand("testplugin:heal"));
        assertNull(server.commandMap.getCommand("cure"));
    }

    @Test
    public void clashingAliasIsLeftAloneWithAWarning() {
        server.commandMap.register("other", new OtherCommand("h"));
        server.commando.register(new Heal());

        assertRuns("h", "other");
        assertRuns("heal", "heal");
        assertRuns("testplugin:h", "heal");
        assertEquals(logged.toString(), 1, logged.size());
        assertTrue(logged.get(0), logged.get(0).startsWith("WARNING") && logged.get(0).contains("/testplugin:h"));

        server.commando.unregister("heal");
        assertRuns("h", "other");
        assertNull(server.commandMap.getCommand("testplugin:h"));
    }

    /** Bukkit's own rule: a command's real name beats another command's alias. */
    @Test
    public void takingOverAnotherCommandsAliasIsLogged() {
        server.commandMap.register("other", new OtherCommand("restore", "heal"));
        server.commando.register(new Heal());

        assertRuns("heal", "heal");
        assertRuns("restore", "other");
        assertEquals(logged.toString(), 1, logged.size());
        assertTrue(logged.get(0), logged.get(0).contains("/restore"));
    }

    @Test
    public void unregisterIgnoresCommandsItDidNotRegister() {
        server.commandMap.register("other", new OtherCommand("heal"));
        server.commando.unregister("heal");
        assertRuns("heal", "other");
    }

    @Test
    public void ordinaryRegistrationLogsNothing() {
        server.commando.register(new Give(), new NewGm(), new Heal());
        assertEquals(Collections.emptyList(), logged);
    }
}
