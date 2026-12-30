package dev.stevanoac.commando;

import dev.stevanoac.commando.annotation.Command;
import org.bukkit.command.CommandSender;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Locale;

import static dev.stevanoac.commando.TestServer.player;
import static org.junit.Assert.*;

/** In Turkish, "I" lowercases to a dotless "ı" and "i" uppercases to a dotted "İ". */
public class TurkishLocaleTest {

    private static int listCalls;

    private final Locale original = Locale.getDefault();

    @Before
    public void useTurkish() {
        listCalls = 0;
        Locale.setDefault(new Locale("tr", "TR"));
    }

    @After
    public void restoreLocale() {
        Locale.setDefault(original);
    }

    public static class Info {
        @Command(name = "info list", aliases = "ITEMS")
        public void list(CommandSender sender) {
            listCalls++;
        }
    }

    @Test
    public void commandsIgnoreCaseInATurkishLocale() {
        TestServer server = new TestServer();
        server.commando.register(new Info());

        server.run(player(), "info LIST");
        server.run(player(), "info items");
        assertEquals(2, listCalls);

        String help = server.run(player(), "info help").toString();
        assertTrue(help, help.contains("INFO"));

        server.commando.unregister("INFO");
        assertNull(server.commandMap.getCommand("info"));
    }
}
