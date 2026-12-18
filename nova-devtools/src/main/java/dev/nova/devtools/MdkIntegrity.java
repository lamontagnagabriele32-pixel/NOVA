package dev.nova.devtools;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import dev.nova.runtime.ModLoader;
import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

final class MdkIntegrity {
    private record FileEntry(String path, String sha256, long size) {}
    private record Manifest(int schema, String version, String minecraft, int java, List<FileEntry> files) {}
    private MdkIntegrity() {}

    static int verify(Path installation) throws IOException {
        Path root = installation.toRealPath();
        Path manifest = root.resolve("mdk.json");
        ProjectBuild.checkedPath(root, manifest);
        if (!Files.isRegularFile(manifest))
            throw new IOException("mdk.json is missing. Use the launcher inside an extracted Nova MDK.");
        Manifest pack;
        try { pack = new Gson().fromJson(Files.readString(manifest), Manifest.class); }
        catch (JsonParseException e) { throw new IOException("Invalid MDK manifest: " + e.getMessage(), e); }
        if (pack == null || pack.schema() != 1 || !ModLoader.NOVA_VERSION.toString().equals(pack.version())
                || !LaunchCommand.TARGET.equals(pack.minecraft()) || pack.java() != 17
                || pack.files() == null || pack.files().isEmpty())
            throw new IOException("Unsupported MDK manifest. Extract a matching MDK.");
        Set<String> listed = new HashSet<>();
        for (FileEntry entry : pack.files()) {
            if (entry == null || entry.path() == null || entry.sha256() == null
                    || !entry.path().matches("[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)*")
                    || !entry.sha256().matches("[a-f0-9]{64}") || entry.size() < 0
                    || Arrays.stream(entry.path().split("/")).anyMatch(n -> n.equals(".") || n.equals(".."))
                    || !listed.add(entry.path().toLowerCase(Locale.ROOT)))
                throw new IOException("Invalid or duplicate MDK manifest entry.");
            Path file = root.resolve(entry.path());
            ProjectBuild.checkedPath(root, file);
            if (!Files.isRegularFile(file) || Files.size(file) != entry.size() || !sha256(file).equals(entry.sha256()))
                throw new IOException("MDK file missing or changed: " + entry.path());
        }
        Path lib = root.resolve("lib");
        ProjectBuild.checkedPath(root, lib);
        try (var jars = Files.list(lib)) {
            for (Path file : jars.toList()) {
                String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                if (name.endsWith(".jar") && !listed.contains("lib/" + name))
                    throw new IOException("Unlisted library in MDK: " + file.getFileName());
            }
        }
        System.out.println("[NOVA] MDK integrity OK: " + listed.size() + " files (" + pack.version() + ")");
        return 0;
    }

    private static String sha256(Path file) throws IOException {
        MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        try (var input = Files.newInputStream(file)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
