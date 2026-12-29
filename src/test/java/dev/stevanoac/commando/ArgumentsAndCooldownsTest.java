package dev.stevanoac.commando;

import dev.stevanoac.commando.adapter.ArgumentAdapter;
import dev.stevanoac.commando.annotation.Command;
import dev.stevanoac.commando.annotation.Default;
import dev.stevanoac.commando.annotation.Optional;
import dev.stevanoac.commando.argument.CommandArgs;
import dev.stevanoac.commando.cooldown.CooldownManager;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static dev.stevanoac.commando.TestServer.player;
import static org.junit.Assert.*;

public class ArgumentsAndCooldownsTest {

    private static final List<String> calls = new ArrayList<>();

    private final TestServer server = new TestServer();
    private final Player player = player();

    private List<String> run(String commandLine) {
        calls.clear();
        return server.run(player, commandLine);
    }

    private void assertRuns(String commandLine, String expectedCall) {
        List<String> messages = run(commandLine);
        assertEquals("/" + commandLine + " sent " + messages, Collections.singletonList(expectedCall), calls);
    }

    private void assertNotRun(String commandLine, String... expectedMessages) {
        List<String> messages = run(commandLine);
        assertEquals("/" + commandLine + " ran", Collections.emptyList(), calls);
        assertEquals(Arrays.asList(expectedMessages), messages);
    }

    /** A type whose adapter misbehaves. */
    public static class Broken {
    }

    public static class BrokenAdapter implements ArgumentAdapter<Broken> {
        @Override
        public Broken parse(CommandSender sender, String input) {
            throw new IllegalStateException("database offline");
        }

        @Override
        public List<String> suggest(CommandSender sender, String currentInput) {
            return null;
        }
    }

    public static class Commands {
        @Command(name = "pay")
        public void pay(CommandSender sender, double amount) {
            calls.add("pay " + amount);
        }

        @Command(name = "daily", cooldown = 86400)
        public void daily(CommandSender sender, int slot) {
            calls.add("daily " + slot);
        }

        @Command(name = "build undo")
        public void undo(CommandSender sender) {
            calls.add("undo");
        }

        @Command(name = "page", usage = "/{label} [number]")
        public void page(CommandSender sender, @Optional Integer number) {
            calls.add("page " + number);
        }

        @Command(name = "say")
        public void say(CommandSender sender, String[] words) {
            calls.add("say " + String.join(" ", words));
        }

        @Command(name = "raw")
        public void raw(CommandArgs args) {
            calls.add("raw " + args.joinArgs(0));
        }

        @Command(name = "load", cooldown = 60)
        public void load(CommandSender sender, Broken broken) {
            calls.add("load");
        }

        @Command(name = "group load")
        public void groupLoad(CommandSender sender, int slot, Broken broken) {
            calls.add("group load");
        }
    }

    @Command(name = "menu")
    public static class Menu {
        @Default
        public void open(CommandSender sender) {
            calls.add("menu");
        }
    }

    public ArgumentsAndCooldownsTest() {
        server.commando.registerAdapter(Broken.class, new BrokenAdapter());
        server.commando.register(new Commands(), new Menu());
    }

    // --- 6. Non-finite doubles ---

    @Test
    public void nonFiniteDoublesAreRejected() {
        for (String input : Arrays.asList("NaN", "Infinity", "-Infinity", "1e999")) {
            List<String> messages = run("pay " + input);
            assertEquals(input, Collections.emptyList(), calls);
            assertEquals("§c'" + input + "' is not a valid decimal number.", messages.get(0));
        }
        assertRuns("pay -2.5", "pay -2.5");
    }

    // --- 7. Cooldown timing ---

    @Test
    public void rejectedArgumentsDoNotStartTheCooldown() {
        run("daily");
        run("daily abc");
        run("daily 1 extra");
        assertRuns("daily 1", "daily 1");
        assertNotRun("daily 1", "§cPlease wait 86400s before using this command again.");
    }

    // --- 8. Relogging ---

    @Test
    public void activeCooldownsSurviveQuitting() {
        assertRuns("daily 1", "daily 1");
        server.commando.getCooldownManager().onPlayerQuit(new PlayerQuitEvent(player, ""));
        run("daily 1");
        assertEquals(Collections.emptyList(), calls);
    }

    @Test
    public void expiredCooldownsOfAnyPlayerAreCleanedUpOnQuit() throws Exception {
        CooldownManager cooldowns = new CooldownManager();
        UUID active = UUID.randomUUID();
        cooldowns.applyCooldown(UUID.randomUUID(), "short", 1);
        cooldowns.applyCooldown(active, "short", 1);
        cooldowns.applyCooldown(active, "long", 60);
        Thread.sleep(1100);

        cooldowns.onPlayerQuit(new PlayerQuitEvent(player, ""));

        Field field = CooldownManager.class.getDeclaredField("cooldowns");
        field.setAccessible(true);
        Map<?, ?> stored = (Map<?, ?>) field.get(cooldowns);
        assertEquals(Collections.singleton(active), stored.keySet());
        assertEquals(Collections.singleton("long"), ((Map<?, ?>) stored.get(active)).keySet());
    }

    // --- 9. Extra words ---

    @Test
    public void extraWordsShowUsage() {
        assertNotRun("build undo the tower", "§cUnexpected argument: the", "§cUsage: /build undo");
        assertNotRun("page 2 3", "§cUnexpected argument: 3", "§cUsage: /page [number]");
        assertNotRun("menu typo", "§cUnexpected argument: typo", "§cUsage: /menu");
        assertRuns("build undo", "undo");
        assertRuns("page 2", "page 2");
        assertRuns("page", "page null");
        assertRuns("menu", "menu");
    }

    @Test
    public void arrayAndCommandArgsMethodsStillTakeAnyNumberOfWords() {
        assertRuns("say hello big world", "say hello big world");
        assertRuns("raw hello big world", "raw hello big world");
    }

    // --- 10. Adapter failures ---

    @Test
    public void adapterExceptionIsLoggedAndReported() {
        List<LogRecord> logged = new ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                logged.add(record);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        Logger logger = Logger.getLogger("test-plugin");
        logger.addHandler(handler);
        try {
            server.commando.setInternalErrorMessage("&cOops.");
            assertNotRun("load x", "§cOops.");
            assertNotRun("load x", "§cOops."); // and no cooldown was started
        } finally {
            logger.removeHandler(handler);
        }
        assertEquals("database offline", logged.get(0).getThrown().getMessage());
    }

    @Test
    public void nullSuggestionsAreTreatedAsEmpty() {
        assertEquals(Collections.emptyList(), server.complete(player, "load "));
        assertEquals(Collections.emptyList(), server.complete(player, "group load 1 "));
    }
}
