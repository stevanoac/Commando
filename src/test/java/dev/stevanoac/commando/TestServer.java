package dev.stevanoac.commando;

import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginLoader;
import org.bukkit.plugin.SimplePluginManager;
import org.mockito.ArgumentCaptor;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** A real Bukkit command map and plugin manager around a mocked server and plugin. */
public class TestServer {

    public final SimpleCommandMap commandMap;
    public final Commando commando;

    public TestServer() {
        Server server = mock(Server.class);
        when(server.getLogger()).thenReturn(Logger.getLogger("test-server"));
        commandMap = new SimpleCommandMap(server);
        SimplePluginManager pluginManager = new SimplePluginManager(server, commandMap);
        when(server.getPluginManager()).thenReturn(pluginManager);
        if (Bukkit.getServer() == null) {
            Bukkit.setServer(server); // Command timings look the server up statically
        }

        Plugin plugin = mock(Plugin.class);
        when(plugin.getServer()).thenReturn(server);
        when(plugin.getName()).thenReturn("TestPlugin");
        when(plugin.getLogger()).thenReturn(Logger.getLogger("test-plugin"));
        when(plugin.isEnabled()).thenReturn(true);
        PluginLoader loader = mock(PluginLoader.class);
        when(plugin.getPluginLoader()).thenReturn(loader);

        commando = new Commando(plugin);
    }

    public static Player player(String... permissions) {
        Player player = withPermissions(mock(Player.class), permissions);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        return player;
    }

    public static CommandSender console(String... permissions) {
        return withPermissions(mock(CommandSender.class), permissions);
    }

    private static <T extends CommandSender> T withPermissions(T sender, String... permissions) {
        List<String> granted = Arrays.asList(permissions);
        when(sender.hasPermission(any(String.class))).thenAnswer(call -> granted.contains(call.<String>getArgument(0)));
        return sender;
    }

    /** Runs a command line and returns the messages it sent. */
    public List<String> run(CommandSender sender, String commandLine) {
        clearInvocations(sender);
        commandMap.dispatch(sender, commandLine);
        ArgumentCaptor<String> messages = ArgumentCaptor.forClass(String.class);
        verify(sender, atLeast(0)).sendMessage(messages.capture());
        return messages.getAllValues();
    }

    public List<String> complete(CommandSender sender, String commandLine) {
        List<String> suggestions = commandMap.tabComplete(sender, commandLine);
        return suggestions != null ? suggestions : Collections.<String>emptyList();
    }
}
