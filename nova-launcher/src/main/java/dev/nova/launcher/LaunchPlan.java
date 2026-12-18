package dev.nova.launcher;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;

/** Builds the command line of the game JVM. The JVM's main class is Nova's GameMain, which then calls Minecraft's real main. */
public final class LaunchPlan {
    public record Options(Path java, String user, Path gameDir, List<Path> novaClasspath, List<Path> modProjects,
                          List<String> extraJvmArgs, long parentPid) {}
    public record Plan(List<String> command, String mainClass, String realMain, String classpath) {}

    private LaunchPlan() {}

    public static UUID offlineUuid(String name) { return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)); }

    public static Plan build(GameVersion v, Installer.Installed inst, Options o, Rules.Env env) {
        List<String> cp = new ArrayList<>();
        for (Path l : inst.libraries()) cp.add(l.toString());
        cp.add(inst.clientJar().toString());
        for (Path p : o.novaClasspath()) cp.add(p.toString());
        String classpath = String.join(File.pathSeparator, cp);

        System.out.println("[nova-launcher] DEBUG: game JVM classpath = " + classpath);

        Map<String, String> vars = new HashMap<>();
        vars.put("auth_player_name", o.user());
        vars.put("version_name", v.id());
        vars.put("game_directory", o.gameDir().toString());
        vars.put("assets_root", inst.assetsRoot().toString());
        vars.put("assets_index_name", v.assetIndexId());
        vars.put("auth_uuid", offlineUuid(o.user()).toString().replace("-", ""));
        vars.put("auth_access_token", "0");
        vars.put("clientid", "");
        vars.put("auth_xuid", "");
        vars.put("user_type", "legacy");
        vars.put("version_type", "Nova");
        vars.put("natives_directory", inst.nativesDir().toString());
        vars.put("launcher_name", "Nova");
        vars.put("launcher_version", "0.1.0");
        vars.put("classpath", classpath);
        vars.put("classpath_separator", File.pathSeparator);
        vars.put("library_directory", inst.libraries().isEmpty() ? "" : inst.libraries().get(0).getParent().toString());

        List<String> cmd = new ArrayList<>();
        cmd.add(o.java().toString());
        cmd.addAll(o.extraJvmArgs());
        cmd.addAll(GameVersion.resolveArgs(v.jvmArgs(), env, vars));
        StringJoiner mods = new StringJoiner(File.pathSeparator);
        for (Path m : o.modProjects()) mods.add(m.toString());
        cmd.add("-Dnova.realMain=" + v.mainClass());
        cmd.add("-Dnova.mods=" + mods);
        cmd.add("-Dnova.parentPid=" + o.parentPid());
        cmd.add("-Dnova.mcVersion=" + v.id());
        cmd.add("dev.nova.launcher.GameMain");
        cmd.addAll(GameVersion.resolveArgs(v.gameArgs(), env, vars));
        return new Plan(List.copyOf(cmd), "dev.nova.launcher.GameMain", v.mainClass(), classpath);
    }
}
