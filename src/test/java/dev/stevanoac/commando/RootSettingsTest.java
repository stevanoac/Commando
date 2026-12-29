package dev.stevanoac.commando;

import dev.stevanoac.commando.annotation.Command;
import dev.stevanoac.commando.annotation.Default;
import dev.stevanoac.commando.annotation.Help;
import dev.stevanoac.commando.help.HelpPaginator;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static dev.stevanoac.commando.TestServer.console;
import static dev.stevanoac.commando.TestServer.player;
import static org.junit.Assert.*;

public class RootSettingsTest {

    private static final String NO_PERMISSION = "§cYou do not have permission to execute this command.";
    private static final String PLAYER_ONLY = "§cThis command can only be executed by players.";

    private static final List<String> calls = new ArrayList<>();

    private final TestServer server = new TestServer();

    private void assertRuns(CommandSender sender, String commandLine, String expectedCall) {
        calls.clear();
        List<String> messages = server.run(sender, commandLine);
        assertEquals("/" + commandLine + " sent " + messages, Collections.singletonList(expectedCall), calls);
    }

    private void assertRefused(CommandSender sender, String commandLine, String expectedMessage) {
        calls.clear();
        List<String> messages = server.run(sender, commandLine);
        assertEquals("/" + commandLine + " ran", Collections.emptyList(), calls);
        assertEquals(Collections.singletonList(expectedMessage), messages);
    }

    // --- 1. Classes sharing a root ---

    @Command(name = "eco")
    public static class PublicEco {
        @Command(name = "balance")
        public void balance(CommandSender sender) {
            calls.add("balance");
        }
    }

    @Command(name = "eco", permission = "eco.admin", permissionMessage = "&cAdmins only.", console = true, cooldown = 60)
    public static class AdminEco {
        @Command(name = "reset")
        public void reset(CommandSender sender) {
            calls.add("reset");
        }
    }

    private void checkSharedRoot() {
        assertRuns(player(), "eco balance", "balance");
        assertRefused(player(), "eco reset", "§cAdmins only.");
        assertRefused(console("eco.admin"), "eco balance", PLAYER_ONLY);
        assertRuns(console("eco.admin"), "eco reset", "reset");

        Player admin = player("eco.admin");
        assertRuns(admin, "eco balance", "balance");
        assertRuns(admin, "eco balance", "balance");
        assertRuns(admin, "eco reset", "reset");
        assertRefused(admin, "eco reset", "§cPlease wait 60s before using this command again.");
    }

    @Test
    public void classSettingsStayWithTheirClassWhenPublicClassIsFirst() {
        server.commando.register(new PublicEco(), new AdminEco());
        checkSharedRoot();
    }

    @Test
    public void classSettingsStayWithTheirClassWhenAdminClassIsFirst() {
        server.commando.register(new AdminEco(), new PublicEco());
        checkSharedRoot();
    }

    @Command(name = "eco", aliases = "money")
    public static class AliasedEco {
        @Command(name = "top")
        public void top(CommandSender sender) {
            calls.add("top");
        }
    }

    @Test
    public void classAliasesWorkWhateverTheRegistrationOrder() {
        server.commando.register(new PublicEco(), new AliasedEco());
        assertRuns(player(), "money top", "top");
        assertRuns(player(), "money balance", "balance");
    }

    // --- 2 and 3. Method settings and aliases. Whichever method is scanned first, something would leak. ---

    public static class MethodRoutes {
        @Command(name = "eco give", aliases = "g", permission = "eco.give", description = "Give money")
        public void give(CommandSender sender) {
            calls.add("give");
        }

        @Command(name = "eco reload", aliases = "r", console = true, description = "Reload")
        public void reload(CommandSender sender) {
            calls.add("reload");
        }
    }

    @Test
    public void methodSettingsAffectOnlyThatRoute() {
        server.commando.register(new MethodRoutes());
        assertRuns(player(), "eco reload", "reload");
        assertRefused(console("eco.give"), "eco give", PLAYER_ONLY);
        assertEquals("", server.commandMap.getCommand("eco").getDescription());
    }

    @Test
    public void subcommandAliasesDoNotBecomeCommands() {
        server.commando.register(new MethodRoutes());
        assertNull(server.commandMap.getCommand("g"));
        assertNull(server.commandMap.getCommand("r"));
        assertRuns(player("eco.give"), "eco g", "give");
        assertRuns(player(), "eco r", "reload");
    }

    public static class SingleWord {
        @Command(name = "spec", aliases = "spectate", description = "Spectate")
        public void spec(CommandSender sender) {
            calls.add("spec");
        }
    }

    @Test
    public void singleWordMethodRouteKeepsItsRootAliasAndDescription() {
        server.commando.register(new SingleWord());
        assertRuns(player(), "spectate", "spec");
        assertEquals(Collections.singletonList("spectate"), server.commandMap.getCommand("spec").getAliases());
        assertEquals("Spectate", server.commandMap.getCommand("spec").getDescription());
    }

    @Command(name = "staff admin", aliases = "a")
    public static class NestedClass {
        @Command(name = "wipe", permission = "staff.wipe")
        public void wipe(CommandSender sender) {
            calls.add("wipe");
        }
    }

    @Test
    public void nestedClassAliasBelongsToItsOwnNode() {
        server.commando.register(new NestedClass());
        assertNull(server.commandMap.getCommand("a"));
        assertRuns(player("staff.wipe"), "staff a wipe", "wipe");
    }

    // --- 4. Help ---

    @Command(name = "arena", permission = "arena.admin", permissionMessage = "&cArena admins only.")
    public static class Arena {
        @Command(name = "delete")
        public void delete(CommandSender sender) {
            calls.add("delete");
        }
    }

    public static class ArenaHelp {
        @Help(command = "arena")
        public void help(Player sender, HelpPaginator help) {
            calls.add("help");
        }
    }

    @Test
    public void customHelpIsRefusedWithoutAUsableRoute() {
        server.commando.register(new Arena(), new ArenaHelp());
        assertRefused(player(), "arena", "§cArena admins only.");
        assertRefused(player(), "arena help", "§cArena admins only.");
        assertRefused(console("arena.admin"), "arena help", PLAYER_ONLY);
        assertRuns(player("arena.admin"), "arena help", "help");
        assertRuns(player("arena.admin"), "arena", "help");
    }

    @Test
    public void builtInHelpIsRefusedWithoutAUsableRoute() {
        server.commando.register(new Arena());
        assertRefused(player(), "arena help", "§cArena admins only.");
        assertTrue(server.run(player("arena.admin"), "arena help").toString().contains("arena delete"));
    }

    @Command(name = "eco", permission = "eco.admin")
    public static class AdminEcoHelp {
        @Help(command = "eco")
        public void help(CommandSender sender) {
            calls.add("admin help");
        }
    }

    @Test
    public void customHelpNeedsItsOwnClassPermission() {
        server.commando.register(new PublicEco(), new AdminEcoHelp());
        calls.clear();
        List<String> messages = server.run(player(), "eco help");
        assertEquals(Collections.emptyList(), calls);
        assertTrue(messages.toString(), messages.toString().contains("eco balance"));
        assertRuns(player("eco.admin"), "eco help", "admin help");
    }

    public static class ConsoleRoute {
        @Command(name = "arena reload", console = true)
        public void reload(CommandSender sender) {
            calls.add("reload");
        }
    }

    @Test
    public void playerOnlyHelpMethodUsesTheConfiguredMessage() {
        server.commando.setPlayerOnlyMessage("&ePlayers!");
        server.commando.register(new ConsoleRoute(), new ArenaHelp());
        assertRefused(console(), "arena help", "§ePlayers!");
    }

    // --- 5. Tab completion ---

    @Command(name = "staff")
    public static class Staff {
        @Command(name = "kick", permission = "staff.kick")
        public void kick(CommandSender sender, Boolean silent) {
        }

        @Command(name = "admin wipe", permission = "staff.wipe")
        public void wipe(CommandSender sender, Boolean confirm) {
        }

        @Command(name = "reload", permission = "staff.reload", console = true)
        public void reload(Player sender) {
        }
    }

    @Test
    public void rootIsVisibleOnlyWithAUsableRoute() {
        server.commando.register(new Staff());
        assertEquals(Collections.emptyList(), server.complete(player(), "staf"));
        assertEquals(Collections.singletonList("/staff"), server.complete(player("staff.wipe"), "staf"));
        assertRefused(player(), "staff", NO_PERMISSION);
    }

    @Test
    public void onlyUsableSubcommandsAndArgumentsAreSuggested() {
        server.commando.register(new Staff());
        Player kicker = player("staff.kick");
        assertEquals(Arrays.asList("help", "kick"), server.complete(kicker, "staff "));
        assertFalse(server.complete(kicker, "staff kick ").isEmpty());
        assertEquals(Collections.emptyList(), server.complete(kicker, "staff admin "));
        assertEquals(Collections.emptyList(), server.complete(kicker, "staff admin wipe "));

        Player wiper = player("staff.wipe");
        assertEquals(Arrays.asList("admin", "help"), server.complete(wiper, "staff "));
        assertFalse(server.complete(wiper, "staff admin wipe ").isEmpty());
        assertEquals(Collections.emptyList(), server.complete(wiper, "staff kick "));
    }

    @Test
    public void consoleIsNotOfferedMethodsThatNeedAPlayerSender() {
        server.commando.register(new Staff());
        assertEquals(Collections.emptyList(), server.complete(console("staff.reload"), "staff "));
        assertRefused(console("staff.reload"), "staff reload", PLAYER_ONLY);
    }

    @Command(name = "shop")
    public static class ShopWithHelpRoute {
        @Default
        public void open(CommandSender sender) {
        }

        @Command(name = "help", permission = "shop.help")
        public void help(CommandSender sender) {
        }
    }

    @Test
    public void explicitHelpRouteIsSuggestedOnlyWhenUsable() {
        server.commando.register(new ShopWithHelpRoute());
        assertEquals(Collections.emptyList(), server.complete(player(), "shop "));
        assertEquals(Collections.emptyList(), server.complete(player(), "shop help "));
        assertEquals(Collections.singletonList("help"), server.complete(player("shop.help"), "shop "));
    }
}
