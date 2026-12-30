package dev.stevanoac.commando.internal;

import dev.stevanoac.commando.help.HelpEntry;

import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Predicate;

/**
 * Trie / Prefix-tree node representing a token in a whitespace-separated command path.
 */
public class RouteNode {

    private final String token;
    private final RouteNode parent;
    private final Map<String, RouteNode> children = new HashMap<>();
    private final List<RouteNode> uniqueChildren = new ArrayList<>();
    private final List<String> aliases = new ArrayList<>();

    private RouteHandler handler;

    public RouteNode(String token, RouteNode parent) {
        this.token = token.toLowerCase(Locale.ROOT);
        this.parent = parent;
    }

    public RouteNode getOrCreateChild(String childToken) {
        String lower = childToken.toLowerCase(Locale.ROOT);
        RouteNode existing = children.get(lower);
        if (existing == null) {
            existing = new RouteNode(lower, this);
            children.put(lower, existing);
            uniqueChildren.add(existing);
        } else if (!existing.token.equals(lower)) {
            throw new IllegalArgumentException("'" + lower + "' is already an alias of " + existing.describe());
        }
        return existing;
    }

    public void addAlias(String alias, RouteNode childNode) {
        String lower = alias.toLowerCase(Locale.ROOT);
        RouteNode existing = children.get(lower);
        if (existing != null && existing != childNode) {
            throw new IllegalArgumentException("alias '" + lower + "' is already used by " + existing.describe());
        }
        children.put(lower, childNode);
        if (!childNode.aliases.contains(lower)) {
            childNode.aliases.add(lower);
        }
    }

    public RouteNode findChild(String childToken) {
        return children.get(childToken.toLowerCase(Locale.ROOT));
    }

    public void collectHelpEntries(List<HelpEntry> list) {
        if (handler != null) {
            String syntax = handler.getFullRoute() + handler.getParameterSyntax();

            list.add(new HelpEntry(
                    syntax,
                    handler.getDescription(),
                    handler.getPermission(),
                    handler.isConsole()
            ));
        }

        for (RouteNode child : uniqueChildren) {
            child.collectHelpEntries(list);
        }
    }

    /** Whether this node or any node below it has a handler matching the condition. */
    public boolean anyHandler(Predicate<RouteHandler> condition) {
        if (handler != null && condition.test(handler)) {
            return true;
        }
        for (RouteNode child : uniqueChildren) {
            if (child.anyHandler(condition)) {
                return true;
            }
        }
        return false;
    }

    public String getToken() {
        return token;
    }

    public RouteNode getParent() {
        return parent;
    }

    public Map<String, RouteNode> getChildren() {
        return children;
    }

    public List<RouteNode> getUniqueChildren() {
        return uniqueChildren;
    }

    public List<String> getAliases() {
        return aliases;
    }

    public RouteHandler getHandler() {
        return handler;
    }

    public void setHandler(RouteHandler handler) {
        if (this.handler != null) {
            throw new IllegalArgumentException("the route is already registered by " + describe());
        }
        this.handler = handler;
    }

    /** Names this node's method, or the first one below it, for error messages. */
    private String describe() {
        if (handler != null) {
            Method method = handler.getMethod();
            return "/" + handler.getFullRoute() + " (" + method.getDeclaringClass().getName() + "." + method.getName() + ")";
        }
        return uniqueChildren.isEmpty() ? "'" + token + "'" : uniqueChildren.get(0).describe();
    }

    public boolean hasHandler() {
        return handler != null;
    }
}
