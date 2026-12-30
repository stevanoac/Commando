package dev.stevanoac.commando.internal;

import dev.stevanoac.commando.Commando;
import dev.stevanoac.commando.adapter.ArgumentAdapter;
import dev.stevanoac.commando.argument.CommandArgs;
import dev.stevanoac.commando.cooldown.CooldownManager;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.*;
import java.util.logging.Level;

/**
 * Executes a target command method, managing parameter injection, type adapters,
 * permissions, console rules, and cooldowns.
 */
public class RouteHandler {

    private final Method method;
    private final Object instance;
    private final List<ParameterResolver> allResolvers = new ArrayList<>();
    private final List<ParameterResolver> adapterResolvers = new ArrayList<>();

    private final String fullRoute;
    private final String permission;
    private final String permissionMessage;
    private final boolean console;
    private final long cooldown;
    private final String description;
    private final String usage;

    public RouteHandler(Method method, Object instance, String fullRoute,
                        String permission, String permissionMessage,
                        boolean console, long cooldown, String description, String usage) {
        this.method = method;
        this.instance = instance;
        this.fullRoute = fullRoute;
        this.permission = permission != null ? permission : "";
        this.permissionMessage = permissionMessage != null ? permissionMessage : "";
        this.cooldown = cooldown;
        this.description = description != null ? description : "";
        this.usage = usage != null ? usage : "";

        Parameter[] params = method.getParameters();
        // A method whose sender is a Player can never run from the console
        this.console = console && !(params.length > 0 && params[0].getType().equals(Player.class));
        for (int i = 0; i < params.length; i++) {
            ParameterResolver resolver = new ParameterResolver(params[i], i);
            if (resolver.isVarargsString() && i < params.length - 1) {
                throw new IllegalArgumentException("a String[] parameter takes all remaining words, so it must be last");
            }
            if (resolver.isAdapter() && !resolver.isOptional() && allResolvers.stream().anyMatch(ParameterResolver::isOptional)) {
                throw new IllegalArgumentException("required parameter of type " + resolver.getTargetClass().getName()
                        + " cannot follow an @Optional one");
            }
            allResolvers.add(resolver);
            if (resolver.isAdapter() || resolver.isVarargsString()) {
                adapterResolvers.add(resolver);
            }
        }
    }

    public boolean canUse(CommandSender sender) {
        return (console || sender instanceof Player) && (permission.isEmpty() || sender.hasPermission(permission));
    }

    public boolean execute(CommandSender sender, String label, String[] remainingArgs, Commando framework) {
        // 1. Console vs Player check
        if (!console && !(sender instanceof Player)) {
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&', framework.getPlayerOnlyMessage()));
            return true;
        }

        // 2. Permission check
        if (!permission.isEmpty() && !sender.hasPermission(permission)) {
            String permMsg = !permissionMessage.isEmpty() ? permissionMessage : framework.getNoPermissionMessage();
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&', permMsg));
            return true;
        }

        // 3. Cooldown check
        String cdKey = fullRoute.replace(' ', ':').toLowerCase(Locale.ROOT);
        if (cooldown > 0 && sender instanceof Player) {
            Player player = (Player) sender;
            CooldownManager cdManager = framework.getCooldownManager();

            if (cdManager.isOnCooldown(player.getUniqueId(), cdKey)) {
                long remainingSec = cdManager.getRemainingSeconds(player.getUniqueId(), cdKey);
                double remainingPrecise = cdManager.getRemainingSecondsPrecise(player.getUniqueId(), cdKey);
                String msg = framework.getCooldownMessage()
                        .replace("{seconds}", String.valueOf(remainingSec))
                        .replace("{time}", String.format(Locale.ROOT, "%.1f", remainingPrecise))
                        .replace("{command}", label);
                sender.sendMessage(ChatColor.translateAlternateColorCodes('&', msg));
                return true;
            }
        }

        // 4. Parameter Resolution
        Object[] argsToPass = new Object[allResolvers.size()];
        int argIndex = 0;

        for (int i = 0; i < allResolvers.size(); i++) {
            ParameterResolver resolver = allResolvers.get(i);

            if (resolver.isSender()) {
                argsToPass[i] = sender;
                continue;
            }

            if (resolver.isPlayer()) {
                if (!(sender instanceof Player)) {
                    sender.sendMessage(ChatColor.translateAlternateColorCodes('&', framework.getPlayerOnlyMessage()));
                    return true;
                }
                argsToPass[i] = sender;
                continue;
            }

            if (resolver.isCommandArgs()) {
                Player player = (sender instanceof Player) ? (Player) sender : null;
                argsToPass[i] = new CommandArgs(sender, player, label, remainingArgs);
                continue;
            }

            if (resolver.isVarargsString()) {
                String[] rest = (argIndex < remainingArgs.length)
                        ? Arrays.copyOfRange(remainingArgs, argIndex, remainingArgs.length)
                        : new String[0];
                argsToPass[i] = rest;
                argIndex = remainingArgs.length;
                continue;
            }

            // Adapter-backed parameter
            if (argIndex >= remainingArgs.length) {
                if (resolver.isOptional()) {
                    argsToPass[i] = null;
                    continue;
                }
                send(sender, framework.getMissingArgumentMessage()
                        .replace("{argument}", resolver.getName())
                        .replace("{usage}", getUsageSyntax(label)));
                return true;
            }

            String raw = remainingArgs[argIndex];
            ArgumentAdapter<?> adapter = framework.getAdapter(resolver.getTargetClass());
            if (adapter == null) {
                throw new IllegalStateException("No ArgumentAdapter registered for type: "
                        + resolver.getTargetClass().getName());
            }

            try {
                Object parsed = adapter.parse(sender, raw);
                argsToPass[i] = parsed;
                argIndex++;
            } catch (IllegalArgumentException e) {
                String errorMsg = (e.getMessage() != null) ? e.getMessage() : "Invalid parameter: " + raw;
                sendInvalidArgument(sender, label, framework, errorMsg, resolver.getName(), raw);
                return true;
            } catch (Exception e) {
                framework.getPlugin().getLogger().log(Level.SEVERE, "Argument adapter for "
                        + resolver.getTargetClass().getName() + " failed on command route: " + fullRoute, e);
                send(sender, framework.getInternalErrorMessage());
                return true;
            }
        }

        if (argIndex < remainingArgs.length && allResolvers.stream().noneMatch(ParameterResolver::isCommandArgs)) {
            String extra = remainingArgs[argIndex];
            sendInvalidArgument(sender, label, framework, "Unexpected argument: " + extra, extra, extra);
            return true;
        }

        // 5. Start the cooldown, now that the arguments are known to be valid
        if (cooldown > 0 && sender instanceof Player) {
            framework.getCooldownManager().applyCooldown(((Player) sender).getUniqueId(), cdKey, cooldown);
        }

        // 6. Invoke method
        try {
            method.setAccessible(true);
            method.invoke(instance, argsToPass);
            return true;
        } catch (InvocationTargetException e) {
            Throwable cause = (e.getCause() != null) ? e.getCause() : e;
            framework.getPlugin().getLogger().log(Level.SEVERE, "Exception executing command route: " + fullRoute, cause);
            send(sender, framework.getInternalErrorMessage());
            return true;
        } catch (Exception e) {
            framework.getPlugin().getLogger().log(Level.SEVERE, "Failed to invoke command method: " + method.getName(), e);
            send(sender, framework.getInternalErrorMessage());
            return true;
        }
    }

    private void sendInvalidArgument(CommandSender sender, String label, Commando framework,
                                     String error, String argument, String input) {
        send(sender, framework.getInvalidArgumentMessage()
                .replace("{error}", error)
                .replace("{argument}", argument)
                .replace("{input}", input)
                .replace("{usage}", getUsageSyntax(label)));
    }

    /** Sends a framework message, translating {@code &} codes and splitting on newlines. */
    private static void send(CommandSender sender, String message) {
        for (String line : ChatColor.translateAlternateColorCodes('&', message).split("\n")) {
            sender.sendMessage(line);
        }
    }

    public String getUsageSyntax(String label) {
        if (!usage.isEmpty()) {
            return ChatColor.translateAlternateColorCodes('&', usage.replace("{label}", label));
        }
        return "/" + fullRoute + getParameterSyntax();
    }

    /** The argument part of the syntax, e.g. {@code " <player> [page]"}. */
    public String getParameterSyntax() {
        StringBuilder sb = new StringBuilder();
        for (ParameterResolver resolver : adapterResolvers) {
            sb.append(' ').append(resolver.getSyntax());
        }
        return sb.toString();
    }

    public List<ParameterResolver> getAdapterResolvers() {
        return adapterResolvers;
    }

    public String getFullRoute() {
        return fullRoute;
    }

    public String getPermission() {
        return permission;
    }

    public boolean isConsole() {
        return console;
    }

    public String getDescription() {
        return description;
    }

    public Method getMethod() {
        return method;
    }

    public Object getInstance() {
        return instance;
    }
}
