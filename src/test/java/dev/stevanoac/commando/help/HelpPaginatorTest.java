package dev.stevanoac.commando.help;

import org.bukkit.command.CommandSender;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.*;

public class HelpPaginatorTest {

    private CommandSender sender;

    @Before
    public void setUp() {
        sender = mock(CommandSender.class);
        when(sender.hasPermission(anyString())).thenReturn(true);
    }

    @Test
    public void testDefaultHelpFormat() {
        List<HelpEntry> entries = Arrays.asList(
                new HelpEntry("warp set <name>", "Sets a warp", "", true),
                new HelpEntry("warp to <name>", "Teleports to a warp", "", true)
        );

        HelpPaginator paginator = new HelpPaginator("warp", 5, entries);
        paginator.send(sender);

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(sender, atLeastOnce()).sendMessage(captor.capture());
        List<String> messages = captor.getAllValues();

        assertTrue(messages.get(0).contains("WARP Help (1/1)"));
        assertTrue(messages.get(1).contains("/warp set <name>"));
        assertTrue(messages.get(1).contains("Sets a warp"));
        assertTrue(messages.get(2).contains("/warp to <name>"));
        assertTrue(messages.get(3).contains("Use"));
    }

    @Test
    public void testCustomFormatWithUserTemplate() {
        List<HelpEntry> entries = Arrays.asList(
                new HelpEntry("arena create <name>", "Create an arena", "", true),
                new HelpEntry("arena delete <name>", "Delete an arena", "", true)
        );

        HelpFormat format = new HelpFormat(
                "------\nHelp %page% / %maxPages%",
                "%command% - %description%",
                "------"
        );

        HelpPaginator paginator = new HelpPaginator("arena", 5, entries, format);
        paginator.sendHelp(sender, 1);

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(sender, atLeastOnce()).sendMessage(captor.capture());
        List<String> messages = captor.getAllValues();

        assertEquals(5, messages.size());
        assertEquals("------", messages.get(0));
        assertEquals("Help 1 / 1", messages.get(1));
        assertEquals("arena create <name> - Create an arena", messages.get(2));
        assertEquals("arena delete <name> - Delete an arena", messages.get(3));
        assertEquals("------", messages.get(4));
    }

    @Test
    public void testEmptyDescriptionFormatting() {
        List<HelpEntry> entries = Collections.singletonList(
                new HelpEntry("fly", "", "", true)
        );

        HelpFormat format = new HelpFormat(
                "&8------",
                "&e/%syntax% &7- %description%",
                "&8------"
        );

        HelpPaginator paginator = new HelpPaginator("fly", 5, entries, format);
        paginator.send(sender);

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(sender, atLeastOnce()).sendMessage(captor.capture());
        List<String> messages = captor.getAllValues();

        // Should clean up trailing dash and separator when description is empty
        assertEquals("§e/fly", messages.get(1));
    }

    @Test
    public void testMultiPagePaginationAndPlaceholders() {
        List<HelpEntry> entries = new ArrayList<>();
        for (int i = 1; i <= 7; i++) {
            entries.add(new HelpEntry("item " + i, "Desc " + i, "", true));
        }

        HelpFormat format = HelpFormat.builder()
                .header("&ePage %page% of %maxPages% (Total: %totalEntries%)")
                .entry("&6%syntax% &f: &7%description%")
                .footer("&eNext page: %nextPage%")
                .lastPageFooter("&eYou are on the last page (%page%)")
                .build();

        HelpPaginator paginator = new HelpPaginator("shop", 5, entries, format);

        // Page 1
        paginator.sendHelp(sender, 1);
        ArgumentCaptor<String> captor1 = ArgumentCaptor.forClass(String.class);
        verify(sender, atLeastOnce()).sendMessage(captor1.capture());
        List<String> p1Messages = captor1.getAllValues();

        assertTrue(p1Messages.get(0).contains("Page 1 of 2 (Total: 7)"));
        assertEquals(7, p1Messages.size()); // 1 header + 5 entries + 1 footer
        assertTrue(p1Messages.get(6).contains("Next page: 2"));

        // Page 2 (last page)
        CommandSender sender2 = mock(CommandSender.class);
        when(sender2.hasPermission(anyString())).thenReturn(true);
        paginator.sendHelp(sender2, 2);

        ArgumentCaptor<String> captor2 = ArgumentCaptor.forClass(String.class);
        verify(sender2, atLeastOnce()).sendMessage(captor2.capture());
        List<String> p2Messages = captor2.getAllValues();

        assertTrue(p2Messages.get(0).contains("Page 2 of 2"));
        assertEquals(4, p2Messages.size()); // 1 header + 2 entries + 1 lastPageFooter
        assertTrue(p2Messages.get(3).contains("You are on the last page (2)"));
    }

    @Test
    public void testEmptyEntriesMessage() {
        List<HelpEntry> entries = new ArrayList<>();
        HelpFormat format = HelpFormat.builder()
                .emptyMessage("&cNo commands found for /%command%!")
                .build();

        HelpPaginator paginator = new HelpPaginator("test", 5, entries, format);
        paginator.send(sender);

        verify(sender).sendMessage("§cNo commands found for /test!");
    }

    @Test
    public void testSetFormatMutator() {
        List<HelpEntry> entries = Collections.singletonList(
                new HelpEntry("test run", "Runs a test", "", true)
        );

        HelpPaginator paginator = new HelpPaginator("test", 5, entries);
        paginator.setFormat("=== Header ===", "> %command%", "=== Footer ===");
        paginator.send(sender);

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(sender, atLeastOnce()).sendMessage(captor.capture());
        List<String> messages = captor.getAllValues();

        assertEquals("=== Header ===", messages.get(0));
        assertEquals("> test run", messages.get(1));
        assertEquals("=== Footer ===", messages.get(2));
    }
}
