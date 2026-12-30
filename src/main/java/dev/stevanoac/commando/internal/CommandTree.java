package dev.stevanoac.commando.internal;

import dev.stevanoac.commando.Commando;
import dev.stevanoac.commando.adapter.ArgumentAdapter;
import dev.stevanoac.commando.annotation.Command;
import dev.stevanoac.commando.help.HelpEntry;
import dev.stevanoac.commando.help.HelpPaginator;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.lang.reflect.Method;
import java.util.*;

/**
 * Root route tree managing path-based subcommands, automatic tab-completion,
 * and paginated help routing.
 */
public class CommandTree {

    private final String rootName;
    private final List<String> aliases = new ArrayList<>();
    private String description = "";
    private String usage = "";
    private String permissionMessage = "";
    private final Commando framework;

    private final RouteNode rootNode;
    private HelpHandler helpHandler;
    private HelpPaginator cachedPaginator;

    public CommandTree(Commando framework, String rootName) {
        this.framework = Objects.requireNonNull(framework, "CommandFramework cannot be null");
        this.rootName = rootName.toLowerCase(Locale.ROOT);
        this.rootNode = new RouteNode(this.rootName, null);
    }

    /** Applies the class-level settings that belong to the class's own path rather than to its routes. */
    public void applyClassSettings(String classPath, Command classAnnotation) {
        RouteNode node = describeNode(classPath, classAnnotation);
        if (node == rootNode && permissionMessage.isEmpty()) {
            permissionMessage = classAnnotation.permissionMessage();
        }
    }

    /** Finds or creates the node for a path, adding its aliases and, for the root, its description and usage. */
    private RouteNode describeNode(String fullPath, Command annotation) {
        String[] tokens = fullPath.trim().split("\\s+");
        RouteNode node = rootNode;
        for (int i = 1; i < tokens.length; i++) {
            node = node.getOrCreateChild(tokens[i]);
        }

        for (String alias : annotation.aliases()) {
            if (node != rootNode) {
                node.getParent().addAlias(alias, node);
            } else if (!aliases.contains(alias.toLowerCase(Locale.ROOT))) {
                aliases.add(alias.toLowerCase(Locale.ROOT));
            }
        }

        if (node == rootNode) {
            description = description.isEmpty() ? annotation.description() : description;
            usage = usage.isEmpty() ? annotation.usage() : usage;
        }
        return node;
    }

    /**
     * @param classAnnotation settings the route inherits when it has none of its own, or null
     * @throws IllegalArgumentException naming the method, if its signature or route cannot be used
     */
    public void registerRoute(String fullPath, Command annotation, Command classAnnotation, Method method, Object instance) {
        try {
            RouteHandler handler = createHandler(fullPath, annotation, classAnnotation, method, instance);
            describeNode(fullPath, annotation).setHandler(handler);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Cannot register /" + fullPath + " (" + method.getDeclaringClass().getName()
                    + "." + method.getName() + "): " + e.getMessage(), e);
        }
        cachedPaginator = null; // Invalidate cached paginator
    }

    private RouteHandler createHandler(String fullPath, Command annotation, Command classAnnotation, Method method, Object instance) {
        String routePermission = annotation.permission();
        String routePermMsg = annotation.permissionMessage();
        boolean routeConsole = annotation.console();
        long routeCooldown = annotation.cooldown();
        if (classAnnotation != null) {
            routePermission = !routePermission.isEmpty() ? routePermission : classAnnotation.permission();
            routePermMsg = !routePermMsg.isEmpty() ? routePermMsg : classAnnotation.permissionMessage();
            routeConsole = routeConsole || classAnnotation.console();
            routeCooldown = routeCooldown > 0 ? routeCooldown : classAnnotation.cooldown();
        }

        RouteHandler handler = new RouteHandler(
                method,
                instance,
                fullPath,
                routePermission,
                routePermMsg,
                routeConsole,
                routeCooldown,
                annotation.description(),
                annotation.usage()
        );

        for (ParameterResolver resolver : handler.getAdapterResolvers()) {
            if (resolver.isAdapter() && framework.getAdapter(resolver.getTargetClass()) == null) {
                throw new IllegalArgumentException("no ArgumentAdapter is registered for parameter type "
                        + resolver.getTargetClass().getName() + ". Call registerAdapter before register.");
            }
        }
        return handler;
    }

    public void setHelpHandler(HelpHandler helpHandler) {
        this.helpHandler = helpHandler;
        this.cachedPaginator = null;
    }

    public void invalidatePaginator() {
        this.cachedPaginator = null;
    }

    public HelpPaginator getPaginator() {
        if (cachedPaginator == null) {
            List<HelpEntry> entries = new ArrayList<>();
            rootNode.collectHelpEntries(entries);
            int perPage = (helpHandler != null) ? helpHandler.getEntriesPerPage() : 6;
            cachedPaginator = new HelpPaginator(rootName, perPage, entries, framework.getHelpFormat());
        }
        return cachedPaginator;
    }

    public boolean execute(CommandSender sender, String label, String[] args) {
        // Fallback or explicit help route: /<root> help [page]. Single-route commands like
        // /ban <player> have no help menu, so "help" stays a normal argument there.
        if (args.length >= 1 && args[0].equalsIgnoreCase("help") && hasHelpMenu()) {
            int page = 1;
            if (args.length >= 2) {
                try {
                    page = Integer.parseInt(args[1]);
                } catch (NumberFormatException ignored) {}
            }
            showHelp(sender, page);
            return true;
        }

        // Traverse path-tree
        RouteNode current = rootNode;
        int matchedTokens = 0;

        for (int i = 0; i < args.length; i++) {
            RouteNode child = current.findChild(args[i]);
            if (child != null) {
                current = child;
                matchedTokens++;
            } else {
                break;
            }
        }

        if (current.hasHandler()) {
            String[] remainingArgs = (matchedTokens < args.length)
                    ? Arrays.copyOfRange(args, matchedTokens, args.length)
                    : new String[0];
            return current.getHandler().execute(sender, label, remainingArgs, framework);
        }

        // If args are empty and rootNode has a handler
        if (args.length == 0 && rootNode.hasHandler()) {
            return rootNode.getHandler().execute(sender, label, args, framework);
        }

        // Dispatch help as default fallback
        showHelp(sender, 1);
        return true;
    }

    /** Shows help to senders who can use at least one route, through the custom @Help handler when they may use it. */
    private void showHelp(CommandSender sender, int page) {
        if (!canUse(sender)) {
            String message = !permissionMessage.isEmpty() ? permissionMessage : framework.getNoPermissionMessage();
            if (!(sender instanceof Player) && !rootNode.anyHandler(RouteHandler::isConsole)) {
                message = framework.getPlayerOnlyMessage();
            }
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&', message));
        } else if (helpHandler != null && helpHandler.isPermitted(sender)) {
            helpHandler.invoke(sender, getPaginator(), page, framework);
        } else {
            getPaginator().sendHelp(sender, page);
        }
    }

    /** Whether the sender can run at least one route. A tree without routes has nothing to restrict. */
    public boolean canUse(CommandSender sender) {
        return rootNode.anyHandler(handler -> handler.canUse(sender)) || !rootNode.anyHandler(handler -> true);
    }

    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        if (args.length == 0) {
            return Collections.emptyList();
        }

        String[] pathPrefix = (args.length > 1) ? Arrays.copyOfRange(args, 0, args.length - 1) : new String[0];
        String tokenToComplete = args[args.length - 1];

        // Walk matched path nodes
        RouteNode current = rootNode;
        int matched = 0;

        for (int i = 0; i < pathPrefix.length; i++) {
            RouteNode child = current.findChild(pathPrefix[i]);
            if (child != null) {
                current = child;
                matched++;
            } else {
                break;
            }
        }

        List<String> suggestions = new ArrayList<>();

        if (matched == pathPrefix.length) {
            // Suggest child subcommands
            for (RouteNode child : current.getUniqueChildren()) {
                if (child.anyHandler(handler -> handler.canUse(sender))) {
                    suggestions.add(child.getToken());
                    suggestions.addAll(child.getAliases());
                }
            }

            if (current == rootNode && hasHelpMenu() && canUse(sender)) {
                suggestions.add("help");
            }

            // If current node has a usable handler, suggest for its first adapter parameter
            if (current.hasHandler() && current.getHandler().canUse(sender)) {
                suggestions.addAll(suggestArgument(current.getHandler(), 0, sender, tokenToComplete));
            }
        } else {
            // Path prefix already diverged into parameters of current node
            if (current.hasHandler() && current.getHandler().canUse(sender)) {
                int argPos = pathPrefix.length - matched;
                suggestions.addAll(suggestArgument(current.getHandler(), argPos, sender, tokenToComplete));
            }
        }

        // Special help page tab-completion: /<root> help [page]
        if (pathPrefix.length == 1 && pathPrefix[0].equalsIgnoreCase("help") && hasHelpMenu() && canUse(sender)) {
            int totalPages = getPaginator().getTotalPages(sender);
            for (int p = 1; p <= totalPages; p++) {
                suggestions.add(String.valueOf(p));
            }
        }

        List<String> matchedList = new ArrayList<>();
        StringUtil.copyPartialMatches(tokenToComplete, suggestions, matchedList);
        Collections.sort(matchedList);
        return matchedList;
    }

    private List<String> suggestArgument(RouteHandler handler, int position, CommandSender sender, String token) {
        List<ParameterResolver> resolvers = handler.getAdapterResolvers();
        if (position >= resolvers.size()) {
            return Collections.emptyList();
        }
        ArgumentAdapter<?> adapter = framework.getAdapter(resolvers.get(position).getTargetClass());
        List<String> suggestions = (adapter != null) ? adapter.suggest(sender, token) : null;
        return (suggestions != null) ? suggestions : Collections.emptyList();
    }

    /** Whether "help" opens the help menu: only with subcommands, and unless a route is named "help". */
    private boolean hasHelpMenu() {
        RouteNode explicitHelp = rootNode.findChild("help");
        return !rootNode.getUniqueChildren().isEmpty() && (explicitHelp == null || !explicitHelp.hasHandler());
    }

    public String getRootName() {
        return rootName;
    }

    public List<String> getAliases() {
        return aliases;
    }

    public String getDescription() {
        return description;
    }

    public String getUsage() {
        return usage;
    }

    public RouteNode getRootNode() {
        return rootNode;
    }
}
