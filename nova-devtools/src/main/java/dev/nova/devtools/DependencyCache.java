package dev.nova.devtools;

import dev.nova.compiler.NovaCompiler;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.security.*;
import java.time.Duration;
import java.util.*;
import java.util.zip.*;

/** Explicit imports of pinned source ZIPs. Never load, build or execute the fetched project. */
final class DependencyCache {
    private static final int LIMIT = 32 * 1024 * 1024;

    private static InputStream source(String input) throws Exception {
        if (!input.contains("://")) return Files.newInputStream(Path.of(input));
        URI uri = URI.create(input);
        if (!"https".equals(uri.getScheme()) || !"raw.githubusercontent.com".equals(uri.getHost())
                || uri.getPort() != -1 || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null)
            throw new IOException("Use a local source ZIP or a raw.githubusercontent.com HTTPS URL without credentials");
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60)).GET().build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() != 200) {
            response.body().close();
            throw new IOException("Dependency HTTP " + response.statusCode());
        }
        return response.body();
    }

    static int fetch(CliCommands.Arguments args) throws Exception {
        String digest = args.value("--sha256", "");
        if (!digest.matches("[a-f0-9]{64}")) throw new IOException("Provide a trusted lowercase --sha256 digest");
        Path root = Project.open(Path.of(".")).dir();
        Path cache = root.resolve(".nova/dependencies");
        ProjectBuild.checkedPath(root, cache);
        Files.createDirectories(cache);
        Path zip = cache.resolve(digest + ".zip");
        ProjectBuild.checkedPath(root, zip);
        boolean cached = Files.isRegularFile(zip, LinkOption.NOFOLLOW_LINKS);
        String input = args.positions().get(0);
        if (!cached && args.has("--offline") && input.contains("://")) throw new IOException("Offline cache miss");
        byte[] bytes;
        try (InputStream in = cached ? Files.newInputStream(zip) : source(input)) {
            bytes = in.readNBytes(LIMIT + 1);
        }
        if (bytes.length > LIMIT) throw new IOException("Dependency exceeds 32 MiB");
        if (!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(digest))
            throw new IOException("Dependency SHA-256 mismatch" + (cached ? " in " + zip : ""));
        Path stage = Files.createTempDirectory(cache, "source-");
        try {
            unpack(bytes, stage);
            Project project = Project.open(stage);
            if (!ProjectBuild.source(project, NovaCompiler.check(project.mainFile().toString(), Files.readString(project.mainFile()))))
                throw new IOException("Invalid dependency source");
            if (!cached) {
                Path tmp = Files.createTempFile(cache, "fetch-", ".part");
                try { Files.write(tmp, bytes); Files.move(tmp, zip); }
                finally { Files.deleteIfExists(tmp); }
            }
            // Fresh extraction avoids trusting edits to earlier materializations.
            System.out.println("[NOVA] Verified " + project.manifest().id() + "@" + project.manifest().version()
                    + (cached ? " from cache" : "") + ". Review before use: --mod " + root.relativize(stage));
            stage = null;
            return 0;
        } finally {
            if (stage != null) ProjectBuild.deleteTree(stage);
        }
    }

    private static void unpack(byte[] data, Path root) throws IOException {
        int left = LIMIT, count = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                String name = entry.getName();
                if (++count > 2048 || name.length() > 240 || !name.matches("[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)*/?")
                        || Arrays.stream(name.split("/")).anyMatch(s -> s.startsWith(".") || s.endsWith("."))
                        || name.startsWith("build/") || name.endsWith(".class") || name.endsWith(".jar"))
                    throw new IOException("Unsupported dependency ZIP path or entry count");
                Path file = root.resolve(name).normalize();
                if (!file.startsWith(root)) throw new IOException("Unsafe dependency entry");
                if (entry.isDirectory()) { Files.createDirectories(file); continue; }
                Files.createDirectories(file.getParent());
                byte[] contents = zip.readNBytes(left + 1);
                left -= contents.length;
                if (left < 0) throw new IOException("Expanded dependency exceeds 32 MiB");
                Files.write(file, contents, StandardOpenOption.CREATE_NEW);
            }
        }
    }
}
