package dev.nova.launcher;

import dev.nova.api.Json;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Materializes the files a version needs under a root directory (official layout: versions/ libraries/ assets/). */
public final class Installer {
    public record Installed(Path clientJar, List<Path> libraries, Path assetsRoot, Path nativesDir) {}
    private Installer() {}

    public static Installed install(GameVersion v, Path root, Downloader d, boolean withAssets, java.util.function.Consumer<String> log) throws IOException {
        Path client = d.fetch(v.client().url(), root.resolve("versions").resolve(v.id()).resolve(v.id() + ".jar"), v.client().sha1(), v.client().size());
        log.accept("[install] client jar ok: " + client);
        List<Path> libs = new ArrayList<>();
        for (GameVersion.Library l : v.libraries()) {
            Path dest = root.resolve("libraries").resolve(safeRel(l.artifact().path()));
            libs.add(d.fetch(l.artifact().url(), dest, l.artifact().sha1(), l.artifact().size()));
        }
        log.accept("[install] " + libs.size() + " libraries ok");
        Path assets = root.resolve("assets");
        if (withAssets) installAssets(v, assets, d, log);
        Path natives = root.resolve("versions").resolve(v.id()).resolve("natives");
        Files.createDirectories(natives);
        return new Installed(client, List.copyOf(libs), assets, natives);
    }

    @SuppressWarnings("unchecked")
    static void installAssets(GameVersion v, Path assets, Downloader d, java.util.function.Consumer<String> log) throws IOException {
        Path idx = d.fetch(v.assetIndex().url(), assets.resolve("indexes").resolve(v.assetIndexId() + ".json"), v.assetIndex().sha1(), v.assetIndex().size());
        Map<String, Object> objects = (Map<String, Object>) ((Map<String, Object>) Json.parse(Files.readString(idx))).get("objects");
        int n = 0;
        for (Map.Entry<String, Object> e : objects.entrySet()) {
            Map<String, Object> o = (Map<String, Object>) e.getValue();
            String hash = (String) o.get("hash");
            if (!hash.matches("[0-9a-f]{40}")) throw new IOException("bad asset hash for " + e.getKey());
            String h2 = hash.substring(0, 2);
            d.fetch("https://resources.download.minecraft.net/" + h2 + "/" + hash, assets.resolve("objects").resolve(h2).resolve(hash), hash, ((Number) o.get("size")).longValue());
            n++;
        }
        log.accept("[install] " + n + " assets ok");
    }

    /** Offline mode: no network; every file must already exist. clientOverride (jar or directory) replaces the version's client jar. */
    public static Installed local(GameVersion v, Path root, Path clientOverride) throws IOException {
        Path client = clientOverride != null ? clientOverride : root.resolve("versions").resolve(v.id()).resolve(v.id() + ".jar");
        if (!Files.exists(client)) throw new IOException("client jar not found: " + client + " (run without --offline to download it)");
        List<Path> libs = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (GameVersion.Library l : v.libraries()) {
            Path p = root.resolve("libraries").resolve(safeRel(l.artifact().path()));
            if (Files.isRegularFile(p)) libs.add(p); else missing.add(l.name());
        }
        if (!missing.isEmpty()) throw new IOException(missing.size() + " librar" + (missing.size() == 1 ? "y" : "ies") + " missing in offline mode, e.g. " + missing.get(0));
        Path natives = root.resolve("versions").resolve(v.id()).resolve("natives");
        Files.createDirectories(natives);
        return new Installed(client, List.copyOf(libs), root.resolve("assets"), natives);
    }

    /** Rejects absolute paths and '..' so a malicious JSON cannot write outside the root. */
    static Path safeRel(String p) throws IOException {
        Path rel = Paths.get(p);
        if (rel.isAbsolute() || p.contains("..")) throw new IOException("unsafe path in version JSON: " + p);
        return rel;
    }
}
