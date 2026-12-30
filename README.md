# Commando

**Write commands, not command-handling boilerplate.**

[![JitPack](https://jitpack.io/v/stevanoac/Commando.svg)](https://jitpack.io/#stevanoac/Commando)
[![Java 8+](https://img.shields.io/badge/Java-8%2B-ED8B00)](https://github.com/stevanoac/Commando/blob/master/pom.xml)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.8.8--1.21%2B-59A869.svg)](https://github.com/stevanoac/Commando)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

Commando is a lightweight, annotation-driven command framework for Spigot and Paper (1.8.8–1.21+). Define commands as ordinary Java methods and let Commando handle registration, argument parsing, permissions, tab completion, and help menus.

[Installation](#installation) · [Quick Start](#quick-start) · [Usage](#usage) · [Custom Adapters](#custom-argument-adapters) · [Help Menus](#help-menus) · [License](#license)

## See the difference

Here is the same `/eco give <player> <amount>` command written with the Bukkit API and with Commando. Both handlers validate the same input and display a confirmation. The actual economy transaction is left to your plugin.

### Bukkit

```java
@Override
public boolean onCommand(CommandSender sender, Command command,
                         String label, String[] args) {
    if (!sender.hasPermission("eco.admin")) {
        sender.sendMessage("You do not have permission.");
        return true;
    }

    if (args.length != 3 || !args[0].equalsIgnoreCase("give")) {
        sender.sendMessage("Usage: /eco give <player> <amount>");
        return true;
    }

    Player target = Bukkit.getPlayer(args[1]);
    if (target == null) {
        sender.sendMessage("Player not found.");
        return true;
    }

    double amount;
    try {
        amount = Double.parseDouble(args[2]);
    } catch (NumberFormatException e) {
        sender.sendMessage("Invalid amount.");
        return true;
    }

    sender.sendMessage("Amount: $" + amount + " for " + target.getName());
    return true;
}
```

You would also normally declare `eco` in `plugin.yml`, register the executor, and implement a tab completer if you want player suggestions.

### Commando

```java
@Command(name = "eco give", permission = "eco.admin", console = true)
public void giveMoney(CommandSender sender, Player target, double amount) {
    sender.sendMessage("Amount: $" + amount + " for " + target.getName());
}
```

Register the containing command object once. Commando takes care of the routing, permission checks, typed arguments, invalid input handling, and player-name suggestions. There is no command entry to maintain in `plugin.yml`.

## Why Commando?

If you're considering ACF, Cloud, or Lamp, Commando offers a focused alternative for Bukkit-based plugins: a small, annotation-driven API with direct command registration, built-in help, and a Java 8 baseline. It's designed for developers who want readable command handlers and support for legacy as well as modern servers without adopting a broader command abstraction.

| Feature | What you get |
| --- | --- |
| Dynamic registration | Register commands in Java, without command declarations in `plugin.yml`. |
| Typed arguments | Receive players, numbers, booleans, strings, or your own domain objects. |
| Nested commands | Organize commands with paths such as `warp set`. |
| Tab completion | Get automatic suggestions for subcommands and supported argument types. |
| Permissions and cooldowns | Declare access rules and rate limits on the handler. |
| Help menus | Generate paginated, permission-aware help with configurable styling. |
| Legacy support | Java 8 compilation target; designed for Spigot and Paper 1.8.8–1.21+. |

| Traditional Bukkit handler | Commando handler |
| :--- | :--- |
| **29 lines** | **4 lines** |
| █████████████████████████████ | ████ |

**86% less command-handling boilerplate.**

<sub>Illustrative handler comparison, excluding imports and registration.</sub>

## Installation

Commando is available through JitPack. Add the repository and dependency inside the corresponding sections of your `pom.xml`.

**Repository**

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>
```

**Dependency**

```xml
<dependencies>
    <dependency>
        <groupId>com.github.stevanoac</groupId>
        <artifactId>Commando</artifactId>
        <version>v1.0.4</version>
    </dependency>
</dependencies>
```

If your POM already contains these sections, add the entries to the existing sections rather than creating duplicates.

See the [JitPack page](https://jitpack.io/#stevanoac/Commando) for available versions.

> This README describes the next version. Features marked **Unreleased** are not in `v1.0.4`. See [Upgrading from v1.0.4](#upgrading-from-v104-unreleased) for what else will change.

### Shading and relocation

Commando is a library, not a standalone server plugin. Bundle it into your plugin JAR with Maven Shade, and relocate its packages to avoid clashes with other plugins that include the library. Add the following inside `<build><plugins>` in your POM, or merge the relocation into your existing Shade configuration.

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-shade-plugin</artifactId>
    <version>3.5.0</version>
    <executions>
        <execution>
            <phase>package</phase>
            <goals>
                <goal>shade</goal>
            </goals>
            <configuration>
                <relocations>
                    <relocation>
                        <pattern>dev.stevanoac.commando</pattern>
                        <shadedPattern>com.yourname.yourplugin.libs.commando</shadedPattern>
                    </relocation>
                </relocations>
            </configuration>
        </execution>
    </executions>
</plugin>
```

Replace the relocation destination with a package unique to your plugin.

## Quick Start

Let's create a working `/hello` command, then add a subcommand that accepts a player as an argument. These examples assume you already have a Bukkit plugin project and have added Commando using the installation steps above.

### 1. Create your first command

Create `HelloCommand.java` in your plugin's Java package:

```java
@Command(name = "hello", description = "Say hello")
public class HelloCommand {

    @Default
    public void onHello(Player player) {
        player.sendMessage("Hello, " + player.getName() + "!");
    }

    @Command(name = "player", description = "Greet another player")
    public void greet(Player sender, Player target) {
        target.sendMessage("Hello from " + sender.getName() + "!");
        sender.sendMessage("You greeted " + target.getName() + ".");
    }
}
```

The class-level `@Command` defines the root command, `@Default` handles `/hello` without a subcommand, and the method-level `@Command` defines `/hello player <target>`.

### 2. Register it in `onEnable`

In your plugin's main class:

```java
public class MyPlugin extends JavaPlugin {

    private Commando commando;

    @Override
    public void onEnable() {
        this.commando = new Commando(this);
        this.commando.register(new HelloCommand());
    }
}
```

Use your IDE to import Commando's `Commando`, `Command`, and `Default` types and Bukkit's `org.bukkit.entity.Player` and `org.bukkit.plugin.java.JavaPlugin`. Be sure to select Commando's `@Command` annotation, not Bukkit's `Command` class.

You still need a normal `plugin.yml` in `src/main/resources` for Bukkit to load your plugin. You just do not need a `commands:` section for commands registered through Commando:

```yaml
name: MyPlugin
version: 1.0.0
main: com.example.myplugin.MyPlugin
```

Replace `main` with your actual main class's fully qualified name.

### 3. Build and try it in-game

```bash
mvn clean package
```

Place the shaded plugin JAR from `target/` into your server's `plugins/` directory and start (or restart) the server. Make sure another player is online when testing the player argument.

| Command | Expected behavior |
| --- | --- |
| `/hello` | Sends you a personalized greeting. |
| `/hello player Steve` | Sends a greeting to the online player named Steve. |
| `/hello player <TAB>` | Suggests online player names. |
| `/hello player` | Displays usage feedback for the missing argument. |
| `/hello help` | Shows the automatically generated help menu. |

`<TAB>` means pressing the Tab key, not typing the literal text. No `CommandExecutor`, separate tab completer, or command declaration is needed for these handlers.

## Usage

### Command structure

Commands can be grouped under a class-level root or defined using full method-level paths. The first method parameter represents the sender; subsequent parameters represent command arguments.

| Annotation / option | Purpose |
| --- | --- |
| `@Command(name = "warp")` | Defines a command root or a command path. |
| `@Default` | Handles the root without a subcommand. |
| `description = "..."` | Describes the command in help menus. |
| `permission = "warp.admin"` | Restricts access to senders with that permission. |
| `cooldown = 5` | Applies a five-second cooldown. |
| `console = true` | Allows console execution with a `CommandSender` handler. |

A class-level `permission`, `permissionMessage`, `cooldown` or `console` applies to the routes in that class. Several classes can share a root, and each keeps its own settings. Settings on a method apply to that method only.

A cooldown starts when the handler runs, so mistyped arguments don't trigger it. Cooldowns survive relogging, but not a server restart.

### Grouped commands, permissions and cooldowns

For larger plugins, group related commands into a single class. This example shows a warp command structure using permissions, cooldowns, constructor injection, and a console-friendly handler:

```java
@Command(name = "warp", description = "Manage warps")
public class WarpCommand {

    private final MyPlugin plugin;

    public WarpCommand(MyPlugin plugin) {
        this.plugin = plugin;
    }

    @Default
    public void onDefault(Player player) {
        player.sendMessage("Use /warp help to see available commands.");
    }

    @Command(name = "to", permission = "warp.use", description = "Visit a warp")
    public void onTeleport(Player player, String name) {
        // Call your warp service here.
        player.sendMessage("Selected warp: " + name);
    }

    @Command(name = "set", permission = "warp.admin", cooldown = 5,
             description = "Create a warp")
    public void onSet(Player player, String name) {
        // Save the player's location through your warp service here.
        player.sendMessage("Requested warp: " + name);
    }

    @Command(name = "reload", permission = "warp.admin", console = true,
             description = "Reload configuration")
    public void onReload(CommandSender sender) {
        plugin.reloadConfig();
        sender.sendMessage("Configuration reloaded.");
    }
}
```

Register the instance in `onEnable`, alongside any other command objects:

```java
commando.register(new WarpCommand(this));
```

| Command | Sender | Permission |
| --- | --- | --- |
| `/warp` | Player | — |
| `/warp to <name>` | Player | `warp.use` |
| `/warp set <name>` | Player | `warp.admin` (5s cooldown) |
| `/warp reload` | Player or console | `warp.admin` |
| `/warp help [page]` | Help route | Entries filtered by permission |

The warp handlers demonstrate the framework's structure; implement your own warp storage and teleport logic. Because Commando registers instances rather than constructing your classes, you can pass services, managers, or your main plugin through constructors.

### Full command paths

You can also define a route directly on a method instead of grouping it under a class-level root:

```java
public class EconomyCommand {

    @Command(name = "eco give", permission = "eco.admin", console = true)
    public void giveMoney(CommandSender sender, Player target, double amount) {
        // Integrate your economy service here.
        sender.sendMessage("Amount: $" + amount + " for " + target.getName());
    }
}
```

Register with `commando.register(new EconomyCommand());`. The framework resolves the command path and converts the player and amount arguments for you.

### Players and console

Use `Player` as the first parameter for player-only commands. Use `CommandSender` (import `org.bukkit.command.CommandSender`) and explicitly set `console = true` when a command should also work from the console. A `Player` parameter after the sender is a typed argument, not a restriction on the sender.

### Typed arguments

Parameters after the sender are converted from command input automatically. Missing or invalid arguments produce framework-managed feedback.

| Type | Purpose |
| --- | --- |
| `String` | A single word |
| `int`, `Integer` | Whole numbers |
| `double`, `Double` | Decimal numbers |
| `boolean`, `Boolean` | Boolean values |
| `Player` | Online player lookup and name suggestions |
| `String[]` | Remaining arguments |
| `CommandArgs` | Raw argument access and helpers such as `joinArgs()` and `hasPermission()` |

`String[]` must be the last parameter. Any other type needs a [custom adapter](#custom-argument-adapters). Without one, `register` throws an exception naming the method and type.

Extra words are answered with the usage message, unless the handler takes `String[]` or `CommandArgs`. This includes `@Default` handlers, so add a `String[]` parameter to handle unknown subcommands yourself.

#### Argument names in usage messages

Java drops parameter names when compiling, so usage shows the type, such as `/warp set <string>`. To show the real name, as in `/warp set <warpName>`, compile your plugin with `-parameters`:

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-compiler-plugin</artifactId>
    <version>3.11.0</version>
    <configuration>
        <parameters>true</parameters>
    </configuration>
</plugin>
```

### Optional arguments

**Unreleased:** not in `v1.0.4`.

Annotate a trailing parameter with `@Optional` to make it optional. It receives `null` when left out, so use an object type such as `Integer` or `Player`, not a primitive. Optional parameters keep their tab completion and appear as `[name]` in usage and help.

```java
@Command(name = "fly", permission = "fly.use")
public void fly(Player sender, @Optional Player target) {
    Player who = (target != null) ? target : sender;
    who.setAllowFlight(!who.getAllowFlight());
}
```

Commands with no subcommands, such as `/fly`, don't reserve `help`: it is neither suggested nor intercepted, so it stays free for arguments like player names.

### Custom argument adapters

Implement `ArgumentAdapter<T>` to parse your own objects and supply completion suggestions. For example, a minigame plugin can resolve an arena by name:

```java
public class ArenaAdapter implements ArgumentAdapter<Arena> {
    private final ArenaManager manager;

    public ArenaAdapter(ArenaManager manager) {
        this.manager = manager;
    }

    @Override
    public Arena parse(CommandSender sender, String input) throws IllegalArgumentException {
        Arena arena = manager.getArena(input);
        if (arena == null) {
            throw new IllegalArgumentException("Unknown arena: " + input);
        }
        return arena;
    }

    @Override
    public List<String> suggest(CommandSender sender, String currentInput) {
        return manager.getArenaNames().stream()
                .filter(name -> name.toLowerCase(Locale.ROOT)
                        .startsWith(currentInput.toLowerCase(Locale.ROOT)))
                .collect(Collectors.toList());
    }
}
```

An adapter is used only for the exact type it is registered for, not for subclasses. Register it during initialization, before registering command objects that use it:

```java
commando.registerAdapter(Arena.class, new ArenaAdapter(arenaManager));
```

Then use the type directly in a handler on a registered command object:

```java
@Command(name = "arena delete", permission = "arena.admin")
public void deleteArena(Player player, Arena arena) {
    arenaManager.delete(arena);
    player.sendMessage("Deleted arena: " + arena.getName());
}
```

`Arena` and `ArenaManager` represent your plugin's own classes. The containing command object needs access to `arenaManager`, for example through its constructor. Import Commando's `ArgumentAdapter` and the usual Java types (`List`, `Locale`, `Collectors`) and Bukkit `CommandSender`.

### Help menus

Commando generates `/<command> help [page]` with entries filtered by the sender's permissions. For example, `/warp help` displays the first page of warp commands and `/warp help 2` requests the second page. Senders who can't use any of the command's routes get the no-permission message instead. Set the global appearance with `setPaginatorFormat` during initialization:

```java
commando.setPaginatorFormat(
        "&8------\n&eHelp %page% / %maxPages%",
        "&e/%command% &7- %description%",
        "&8------"
);
```

For more control, use `HelpFormat.builder()`:

```java
commando.setHelpFormat(HelpFormat.builder()
        .header("&6/%COMMAND% &7(%page%/%maxPages%)")
        .entry("&e/%syntax% &7- %description%")
        .footer("&7Next: /%command% help %nextPage%")
        .lastPageFooter("&7End of help.")
        .emptyMessage("&cNo available commands.")
        .build());
```

#### Help placeholders

| Placeholder | Available in | Meaning |
| --- | --- | --- |
| `%command%`, `%root%` | Header, footer, empty | Root command |
| `%COMMAND%`, `%ROOT%` | Header, footer, empty | Uppercase root command |
| `%page%` | Header, footer, entry | Active page |
| `%maxPages%`, `%totalPages%` | Header, footer, entry | Total pages |
| `%nextPage%` | Header, footer | Following page |
| `%prevPage%` | Header, footer | Previous page |
| `%totalEntries%` | Header, footer | Number of visible entries |
| `%syntax%`, `%command%` | Entry | Full command path and arguments |
| `%description%` | Entry | Handler description |
| `%permission%` | Entry | Required permission |

Both `%placeholder%` and `{placeholder}` formats are accepted. Minecraft color codes prefixed with `&` are translated automatically.

#### Per-command help

Customize the help handler for a specific root command with `@Help`:

```java
@Help(command = "warp", entriesPerPage = 5)
public void onHelp(CommandSender sender, HelpPaginator help, int page) {
    help.setFormat("&8--- &eWarp Help &8---", "&e/%syntax% &7%description%", "&8---");
    help.send(sender, page);
}
```

If the class containing the `@Help` method has a class-level permission, senders without it see the built-in help instead.

### Framework messages

Override common feedback messages during initialization (after creating the Commando instance):

```java
commando.setPlayerOnlyMessage("&cThis command is only available to players.");
commando.setNoPermissionMessage("&cYou cannot use this command.");
commando.setCooldownMessage("&cTry again in {seconds} seconds.");

// Unreleased: not in v1.0.4
commando.setMissingArgumentMessage("&cMissing <{argument}>\n&7Usage: {usage}");
commando.setInvalidArgumentMessage("&c{error}\n&7Usage: {usage}");
commando.setInternalErrorMessage("&cSomething went wrong.");
```

Use `\n` to send several lines. The invalid-argument message also accepts `{input}`, the text the sender typed, and is used for unexpected extra words too.

### Name clashes

Commando never replaces another plugin's command. If the name is taken, it logs a warning and your command stays available as `/yourplugin:command`. This also applies to a command declared in your own `plugin.yml`, so don't declare Commando's commands there.

Registering the same route twice throws an exception naming both methods. To register a command object again, call `commando.unregister("warp")` first.

## Upgrading from v1.0.4 (unreleased)

These changes will be in the next version:

- **Permissions:** settings no longer leak between classes or methods that share a root. A route that was only protected by another method's permission is now open, so check that each route has its own.
- **Aliases:** an alias on a subcommand no longer creates a command of its own.
- **Arguments:** extra words show the usage message instead of being ignored, and `NaN` and `Infinity` are rejected as numbers.
- **Cooldowns:** relogging no longer clears them. Use `commando.getCooldownManager().clear(uuid)` to do that yourself.
- **Registration:** duplicate routes and unsupported parameter types throw an exception. Adapters must be registered first, and match the exact type.
- **Name clashes:** commands registered by Bukkit or other plugins are no longer replaced, and `unregister` only removes commands registered through the same `Commando` instance.
- **`@Completer`** is deprecated. It never had any effect; use an adapter's `suggest` method.

## Building from source

Clone the repository and build with Maven:

```bash
git clone https://github.com/stevanoac/Commando.git
cd Commando
mvn clean package
```

The compiled JAR is written to `target/`. Run `mvn test` to execute the test suite.

## Contributing

Bug reports, suggestions, and pull requests are welcome. If you encounter an issue, include your server version, Java version, and a minimal command example in a [GitHub issue](https://github.com/stevanoac/Commando/issues).

## License

Commando is distributed under the [MIT License](LICENSE).
