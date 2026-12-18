package dev.nova.devtools;

import dev.nova.compiler.*;
import dev.nova.protocol.PatchStatus;
import dev.nova.runtime.ModLoader;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Terminal entry point shared by the launch scripts and developer integrations. */
public final class NovaCli {
    public static void main(String[] args) throws Exception { System.exit(run(args)); }

    public static int run(String[] args) throws Exception {
        if (args.length == 0 || args[0].equals("--help") || args[0].equals("-h")) {
            CliCommands.help(null);
            return 0;
        }
        if (args.length == 1 && args[0].equals("--version")) args = new String[]{"version"};
        try {
            CliCommands.Command command = CliCommands.find(args[0]);
            if (command == null) throw new IllegalArgumentException("Unknown command " + args[0] + ". Run nova help.");
            if (args.length == 2 && args[1].equals("--help")) {
                CliCommands.help(command);
                return 0;
            }
            CliCommands.Arguments parsed = CliCommands.parse(command, args);
            return switch (command.name()) {
                case "help" -> {
                    if (parsed.has("--json")) {
                        if (!parsed.positions().isEmpty()) throw new IllegalArgumentException("--json expects no command name.");
                        System.out.println(CliCommands.referenceJson());
                        yield 0;
                    }
                    CliCommands.Command target = parsed.positions().isEmpty() ? null : CliCommands.find(parsed.positions().get(0));
                    if (!parsed.positions().isEmpty() && target == null) throw new IllegalArgumentException("Unknown command " + parsed.positions().get(0));
                    CliCommands.help(target);
                    yield 0;
                }
                case "fetch" -> DependencyCache.fetch(parsed);
                case "version" -> version(parsed);
                case "doctor" -> doctor(parsed);
                case "create" -> ProjectCommands.create(parsed);
                case "validate" -> ProjectCommands.graph(parsed, true).isEmpty() ? 1 : 0;
                case "build" -> ProjectCommands.build(parsed);
                case "test" -> ProjectCommands.test(parsed);
                case "clean" -> { ProjectBuild.clean(Project.open(ProjectCommands.projectPath(parsed))); yield 0; }
                case "runClient" -> client(parsed);
                case "install" -> install(parsed);
                case "check" -> check(ProjectCommands.projectPath(parsed));
                case "reload" -> reload(parsed.positions().get(0));
                case "watch" -> watch(parsed.positions().get(0), parsed.positions().size() == 2
                        ? positive(parsed.positions().get(1)) : Integer.MAX_VALUE);
                case "launch" -> LaunchCommand.run(args);
                case "inspect" -> LaunchCommand.inspect(args);
                case "devHost" -> devHost(parsed);
                case "runServer" -> unavailable("Dedicated server support is unavailable in this loader.");
                case "update" -> unavailable("No trusted automatic updater is configured. Verify and extract a new MDK manually.");
                default -> throw new IllegalStateException(command.name());
            };
        } catch (Project.ProjectException | IOException | IllegalArgumentException | IndexOutOfBoundsException e) {
            System.err.println("[NOVA] " + (e instanceof IndexOutOfBoundsException ? "Missing argument. Run nova help." : e.getMessage()));
            return 1;
        }
    }

    private static int unavailable(String reason) {
        System.err.println("[NOVA] " + reason);
        return 4;
    }

    private static int version(CliCommands.Arguments args) throws Project.ProjectException {
        System.out.println("Nova CLI " + ModLoader.NOVA_VERSION + " | Loader " + ModLoader.NOVA_VERSION);
        System.out.println("Minecraft target: " + LaunchCommand.TARGET + " (offline development client)");
        System.out.println("Java " + Runtime.version() + " | " + System.getProperty("java.vm.name")
                + " | " + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        Path dir = ProjectCommands.projectPath(args);
        if (!args.positions().isEmpty() || Files.exists(dir.resolve("nova.mod.json"))) {
            var manifest = Project.open(dir).manifest();
            System.out.println("Project: " + manifest.id() + " " + manifest.version() + " (Nova " + manifest.novaVersion() + ")");
        }
        return 0;
    }

    private static int doctor(CliCommands.Arguments args) throws IOException {
        if (args.has("--verify-mdk")) MdkIntegrity.verify(NovaUtils.novaRoot());
        int result = LaunchCommand.doctor(args.has("--net"));
        Path root = NovaUtils.novaRoot();
        String adapter = NovaUtils.findNovaAdapterJar();
        System.out.println("[NOVA] Installation root: " + root);
        System.out.println("[NOVA] Adapter: " + (adapter == null ? "missing; run the CLI staging build" : adapter));
        if (adapter == null) result = 1;
        System.out.println("[NOVA] Build system: " + (Files.isRegularFile(root.resolve("gradlew"))
                ? "repository Gradle wrapper available" : "project compiler available, repository wrapper absent"));
        Path cache = Path.of(System.getProperty("user.home"), ".nova", "minecraft");
        Path metadata = cache.resolve("versions").resolve(LaunchCommand.TARGET).resolve(LaunchCommand.TARGET + ".json");
        System.out.println("[NOVA] Default Minecraft cache: " + (Files.isRegularFile(metadata)
                ? "version metadata present (run nova install --offline to check libraries)" : "not provisioned; run nova install"));
        Path dir = ProjectCommands.projectPath(args);
        if (!args.positions().isEmpty() || args.has("--mod") || Files.exists(dir.resolve("nova.mod.json"))) {
            if (ProjectCommands.graph(args, true).isEmpty()) result = 1;
        } else System.out.println("[NOVA] No local project. Use nova create NAME or pass a project path.");
        return result;
    }

    private static int client(CliCommands.Arguments args) throws Exception {
        List<String> command = new ArrayList<>(List.of("launch", "--mc", LaunchCommand.TARGET));
        if (args.has("--max-seconds") && Integer.parseInt(args.value("--max-seconds", "")) <= 0)
            throw new IllegalArgumentException("--max-seconds must be positive.");
        if (args.has("--stop-on")) java.util.regex.Pattern.compile(args.value("--stop-on", ""));
        List<Project> projects = ProjectCommands.graph(args, false);
        if (projects.isEmpty()) return 1;
        for (Project project : projects) command.addAll(List.of("--mod", project.dir().toString()));
        addOptions(command, args, List.of(CliCommands.ROOT, CliCommands.JAVA, CliCommands.OFFLINE,
                CliCommands.GAME_DIR, CliCommands.DRY, CliCommands.STOP, CliCommands.LIMIT));
        return LaunchCommand.run(command.toArray(String[]::new));
    }

    private static int install(CliCommands.Arguments args) throws Exception {
        List<String> command = new ArrayList<>(List.of("launch", "--mc", LaunchCommand.TARGET, "--install-only"));
        addOptions(command, args, List.of(CliCommands.ROOT, CliCommands.JAVA, CliCommands.OFFLINE));
        return LaunchCommand.run(command.toArray(String[]::new));
    }

    private static void addOptions(List<String> command, CliCommands.Arguments args, List<CliCommands.Option> options) {
        for (var option : options) {
            if (args.has(option.name())) {
                command.add(option.name());
                if (option.value() != null) command.add(args.value(option.name(), ""));
            }
        }
    }

    private static int positive(String input) {
        int value = Integer.parseInt(input);
        if (value <= 0) throw new IllegalArgumentException("Expected a positive integer.");
        return value;
    }

    private static int devHost(CliCommands.Arguments args) throws Exception {
        var projects = ProjectCommands.graph(args, false);
        if (projects.isEmpty()) return 1;
        List<String> command = new ArrayList<>();
        for (var option : List.of(CliCommands.TICKS, CliCommands.TICK_MS))
            if (args.has(option.name())) positive(args.value(option.name(), ""));
        addOptions(command, args, List.of(CliCommands.TICKS, CliCommands.TICK_MS, CliCommands.AUTO_JOIN));
        projects.forEach(project -> command.add(project.dir().toString()));
        return DevHost.run(command.toArray(String[]::new));
    }

    static int check(Path f) throws IOException {
        String src = Files.readString(f);
        NovaCompiler.Result r = NovaCompiler.check(f.toString(), src);
        System.out.print(r.renderDiagnostics());
        System.out.println(r.ok() ? "OK: no errors in " + f : "FAILED: " + r.diagnostics().size() + " problem(s)");
        return r.ok() ? 0 : 1;
    }

    public static int build(String dir) throws IOException {
        Project p;
        try { p = Project.open(Paths.get(dir)); } catch (Project.ProjectException e) { System.err.println(e.getMessage()); return 1; }

        return ProjectBuild.compile(p, false) ? 0 : 1;
    }

    static int reload(String dir) {
        Project p;
        try { p = Project.open(Paths.get(dir)); } catch (Project.ProjectException e) { System.err.println(e.getMessage()); return 1; }
        return report(ReloadService.reloadOnce(p, 15000));
    }

    static int report(ReloadService.Outcome o) {
        switch (o.kind()) {
            case COMPILE_ERROR -> { System.out.print(o.message()); System.out.println("RELOAD NOT SENT: compile errors. The previous version stays active in the client."); return 1; }
            case NO_SESSION -> { System.out.println("RELOAD NOT SENT: " + o.message()); return 3; }
            default -> {
                System.out.println("RELOAD " + o.message());
                return o.result().status() == PatchStatus.APPLIED ? 0 : o.result().status() == PatchStatus.RESTART_REQUIRED ? 2 : 3;
            }
        }
    }

    /** Polls the main file; sends a patch when its content changes. maxReloads bounds the loop (used by tests). */
    static int watch(String dir, int maxReloads) throws Exception {
        Project p;
        try { p = Project.open(Paths.get(dir)); } catch (Project.ProjectException e) { System.err.println(e.getMessage()); return 1; }
        String last = Files.readString(p.mainFile());
        System.out.println("WATCHING " + p.mainFile() + " (reload on save)");
        int done = 0, rc = 0;
        while (done < maxReloads) {
            Thread.sleep(100);
            String now;
            try { now = Files.readString(p.mainFile()); } catch (IOException e) { continue; }
            if (now.equals(last)) continue;
            Thread.sleep(60); // debounce partially written saves
            try { now = Files.readString(p.mainFile()); } catch (IOException e) { continue; }
            last = now;
            done++;
            System.out.println("CHANGE DETECTED in " + p.mainFile().getFileName());
            rc = report(ReloadService.reloadOnce(p, 15000));
            System.out.flush();
        }
        return rc;
    }

}
