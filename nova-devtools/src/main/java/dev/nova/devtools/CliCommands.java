package dev.nova.devtools;

import com.google.gson.GsonBuilder;
import java.util.*;

/** Public syntax and reference, shared by the parser, help and website. */
final class CliCommands {
    record Option(String name, String value, String description, boolean repeatable) {
        Option(String name, String value, String description) { this(name, value, description, false); }
        String syntax() { return value == null ? name : name + " " + value; }
    }
    record Command(String name, String arguments, String description, List<Option> options,
                   List<String> examples, String output, String errors) {
        String usage() {
            return "nova " + name + (arguments.isEmpty() ? "" : " " + arguments)
                    + (options.isEmpty() ? "" : " [options]");
        }
    }

    static final Option MOD = new Option("--mod", "DIR", "Include another local mod project. Repeat for dependencies.", true);
    static final Option ROOT = new Option("--root", "DIR", "Use an isolated Minecraft cache (default ~/.nova/minecraft).");
    static final Option JAVA = new Option("--java", "FILE", "Use the specified Java 17 executable for the game.");
    static final Option OFFLINE = new Option("--offline", null, "Use existing game files without network access.");
    static final Option GAME_DIR = new Option("--game-dir", "DIR", "Use a separate game directory inside or outside the cache.");
    static final Option DRY = new Option("--dry-run", null, "Prepare the launch and print the JVM command without starting Minecraft.");
    static final Option STOP = new Option("--stop-on", "REGEX", "Stop after matching game output. Intended for smoke tests.");
    static final Option LIMIT = new Option("--max-seconds", "N", "Limit game execution to a positive number of seconds.");
    static final Option MC = new Option("--mc", "ID", "Select Minecraft version metadata. The verified target is 1.20.1.");
    static final Option METADATA = new Option("--version-json", "FILE", "Use explicit Minecraft version metadata.");
    static final Option TICKS = new Option("--ticks", "N", "Stop after N simulated ticks.");
    static final Option TICK_MS = new Option("--tick-ms", "N", "Delay between simulated ticks in milliseconds.");
    static final Option AUTO_JOIN = new Option("--auto-join", null, "Simulate a player join at tick three.");
    static final List<Command> ALL = List.of(
        new Command("help", "[COMMAND]", "Show command help.",
            List.of(new Option("--json", null, "Emit the full machine-readable reference.")),
            List.of("nova help", "nova help build", "nova help --json"), "Command overview or detailed usage.", "1 for an unknown command."),
        new Command("version", "[PROJECT]", "Show CLI, loader, project, Minecraft and Java versions.", List.of(),
            List.of("nova version"), "CLI and loader version, Minecraft target, JVM and OS. Project version when available.", "1 for an invalid explicit project."),
        new Command("doctor", "[PROJECT]", "Check Java, the CLI installation, Minecraft cache and an optional project.",
            List.of(new Option("--net", null, "Probe the official Minecraft download hosts."), new Option("--verify-mdk", null, "Check every extracted file against the MDK manifest."), MOD),
            List.of("nova doctor", "nova doctor --verify-mdk"), "Java and compiler checks, cache state, project validation and build tools.", "1 for a required check failure."),
        new Command("create", "NAME", "Create a source project in a new directory.",
            List.of(new Option("--template", "NAME", "Choose hello-world (default), content, resources or dependency.")),
            List.of("nova create ExampleMod", "nova create GemMod --template content"), "Path to the new project.", "1 for an invalid name, template or existing destination."),
        new Command("validate", "[PROJECT ...]", "Validate source, metadata, dependency graph and packaged resource layout.",
            List.of(MOD), List.of("nova validate", "nova validate --mod ../CoreMod"), "OK: load order, or validation diagnostics.", "1 for an invalid project, incompatible loader, or unresolved dependency."),
        new Command("build", "[PROJECT]", "Compile a project and write a source distribution ZIP.",
            List.of(MOD, new Option("--clean", null, "Remove Nova output for the primary project before compilation."),
                new Option("--verbose", null, "Print project and dependency paths."),
                new Option("--release", null, "Run the loader smoke check before writing the source candidate.")),
            List.of("nova build", "nova build --clean --verbose", "nova build --release"), "BUILD OK and the artifact location.", "1 for validation, compilation, smoke or I/O failure."),
        new Command("fetch", "ZIP_OR_URL", "Verify and stage a pinned Nova source dependency for inspection in the current project.",
            List.of(new Option("--sha256", "HASH", "Required trusted lowercase SHA-256 of the source ZIP."),
                new Option("--offline", null, "Use only local ZIPs and verified cache entries.")),
            List.of("nova fetch core.zip --sha256 HASH --offline"), "The verified mod version and a fresh --mod directory. HTTPS is restricted to raw.githubusercontent.com.",
            "1 for an invalid archive, missing pin, offline cache miss or download failure."),
        new Command("test", "[PROJECT]", "Compile the selected graph and run a loader lifecycle smoke test.",
            List.of(MOD, new Option("--loader", null, "Run the Nova repository Gradle suites from a source installation.")),
            List.of("nova test", "nova test --loader"), "PASS, FAIL and SKIP summary for project checks, or the Gradle suite output.", "1 for project failures. The repository mode forwards the Gradle exit code."),
        new Command("clean", "[PROJECT]", "Remove Nova-generated output for the primary project.", List.of(),
            List.of("nova clean"), "Generated output removed, or no output present.", "1 for an invalid project, linked output path or I/O failure."),
        new Command("runClient", "[PROJECT]", "Build and launch the offline Minecraft development client.",
            List.of(MOD, ROOT, JAVA, OFFLINE, GAME_DIR, DRY, STOP, LIMIT),
            List.of("nova runClient", "nova runClient --offline"), "Mod load and game logs, or the prepared JVM command.", "1 for project or usage errors, 7 for Java, 8 for installation, 124 for timeout. Game exit otherwise."),
        new Command("runServer", "", "Report dedicated server availability.", List.of(),
            List.of("nova runServer"), "Dedicated server support is unavailable.", "4 (unsupported)."),
        new Command("install", "", "Provision or check the local Minecraft development cache for the installed Nova loader.",
            List.of(ROOT, JAVA, OFFLINE), List.of("nova install", "nova install --offline"), "install complete.", "7 for Java, 8 for missing or invalid game files, 1 for usage errors."),
        new Command("update", "", "Report whether automatic Nova updates are available.", List.of(),
            List.of("nova update"), "No trusted automatic updater is configured. Verify and extract a new MDK manually.", "4 (unsupported)."),
        new Command("check", "FILE", "Check one Nova source file without emitting classes.", List.of(),
            List.of("nova check src/main.nova"), "Source diagnostics.", "1 for invalid source or an unreadable file."),
        new Command("reload", "PROJECT", "Request a behavioral patch in an active development session.", List.of(),
            List.of("nova reload ."), "Patch outcome.", "1 for compile or project errors, 2 when restart is required, 3 for an unavailable or rejected patch."),
        new Command("watch", "PROJECT [COUNT]", "Watch the main source and request a reload after each change.", List.of(),
            List.of("nova watch . 1"), "Watch and reload outcomes.", "Returns the final reload status. A positive COUNT ends the watcher after that many changes."),
        new Command("launch", "", "Prepare, inspect the command for, or start the Minecraft development client.",
            List.of(ROOT, MC, METADATA, MOD, JAVA, GAME_DIR, OFFLINE, DRY, STOP, LIMIT,
                new Option("--user", "NAME", "Offline development player name."),
                new Option("--client-jar", "PATH", "Local client override for offline fixtures."),
                new Option("--nova-classpath", "PATHS", "Explicit launch classpath using the OS path separator."),
                new Option("--jvm-arg", "ARG", "Extra child JVM argument.", true),
                new Option("--grace-ms", "N", "Delay before a requested stop."),
                new Option("--no-assets", null, "Skip asset provisioning."),
                new Option("--install-only", null, "Prepare game files and exit."),
                new Option("--allow-any-java", null, "Override Java selection for plumbing tests.")),
            List.of("nova launch --offline --mod . --dry-run"), "Install, command or process logs.", "1 for usage/build errors, 7 for Java, 8 for installation, 124 for timeout. Game exit otherwise."),
        new Command("inspect", "", "Inspect Minecraft launcher metadata against expected fields.", List.of(ROOT, MC, METADATA),
            List.of("nova inspect --mc 1.20.1"), "PASS, FAIL and blocked metadata checks.", "1 for incompatible metadata, 8 for unavailable official metadata."),
        new Command("devHost", "[PROJECT]", "Start the simulated development host with local live reload.",
            List.of(MOD, TICKS, TICK_MS, AUTO_JOIN), List.of("nova devHost", "nova devHost --ticks 3"),
            "Registry declarations, local session readiness, and host logs.", "1 for project or argument errors. 3 if a module cannot load.")
    );

    static Command find(String name) {
        return ALL.stream().filter(command -> command.name().equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    static String referenceJson() {
        return new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create()
                .toJson(Map.of("loaderVersion", dev.nova.runtime.ModLoader.NOVA_VERSION.toString(),
                    "minecraft", LaunchCommand.TARGET, "commands", ALL));
    }

    static void help(Command command) {
        if (command == null) {
            System.out.println("NOVA — Minecraft mod loader CLI\nUsage: nova <command> [options]\n");
            for (Command entry : ALL) System.out.printf("  %-11s %s%n", entry.name(), entry.description());
            System.out.println("\nExamples: nova create ExampleMod, nova help runClient");
            System.out.println("Projects require nova.mod.json and a .nova source. Use JDK 17.");
            return;
        }
        System.out.println(command.usage() + "\n" + command.description());
        for (Option option : command.options()) System.out.println("  " + option.syntax() + "  " + option.description());
        System.out.println("Examples:");
        for (String example : command.examples()) System.out.println("  " + example);
        System.out.println("Output: " + command.output() + "\nExit codes: 0 on success. " + command.errors());
    }

    record Arguments(List<String> positions, Map<String, List<String>> options) {
        boolean has(String option) { return options.containsKey(option); }
        List<String> values(String option) { return options.getOrDefault(option, List.of()); }
        String value(String option, String fallback) { return has(option) ? values(option).get(0) : fallback; }
    }

    static Arguments parse(Command command, String[] input) {
        List<String> positions = new ArrayList<>();
        Map<String, List<String>> options = new LinkedHashMap<>();
        for (int i = 1; i < input.length; i++) {
            String token = input[i];
            if (token.equals("--")) {
                positions.addAll(Arrays.asList(input).subList(i + 1, input.length));
                break;
            }
            if (!token.startsWith("-")) { positions.add(token); continue; }
            Option option = command.options().stream().filter(o -> o.name().equals(token)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Unknown option " + token + " for " + command.name()));
            if (!option.repeatable() && options.containsKey(token))
                throw new IllegalArgumentException("Duplicate option " + token);
            String value = "";
            if (option.value() != null) {
                if (++i == input.length || (input[i].startsWith("--") && !token.equals("--jvm-arg")))
                    throw new IllegalArgumentException(token + " requires " + option.value());
                value = input[i];
            }
            options.computeIfAbsent(token, ignored -> new ArrayList<>()).add(value);
        }
        int max = switch (command.name()) {
            case "validate" -> Integer.MAX_VALUE;
            case "install", "update", "runServer", "launch", "inspect" -> 0;
            case "watch" -> 2;
            default -> 1;
        };
        if (positions.size() > max) throw new IllegalArgumentException("Too many arguments. " + command.usage());
        if (positions.isEmpty() && List.of("create", "check", "reload", "watch", "fetch").contains(command.name()))
            throw new IllegalArgumentException("A " + (command.name().equals("create") ? "project name is required" : "path is required") + ". " + command.usage());
        if (command.name().equals("launch") && options.isEmpty()) throw new IllegalArgumentException("Missing argument. " + command.usage());
        return new Arguments(positions, options);
    }
}
