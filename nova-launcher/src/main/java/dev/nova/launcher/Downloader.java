package dev.nova.launcher;

import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.security.*;
import java.time.Duration;
import java.util.*;

/**
 * Downloads files only from allow-listed hosts over HTTPS and verifies SHA-1 and size before the file
 * becomes visible (temp file + atomic move). Nothing is ever redistributed from the repository.
 */
public final class Downloader {
    public static final Set<String> MOJANG_HOSTS = Set.of("piston-meta.mojang.com", "piston-data.mojang.com",
            "launchermeta.mojang.com", "libraries.minecraft.net", "resources.download.minecraft.net");

    public static final class DownloadException extends IOException { public DownloadException(String m) { super(m); } }

    private final Set<String> allowedHosts;
    private final boolean allowLoopbackHttp; // tests only
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(15)).build();
    public int requests = 0;

    public Downloader(Set<String> allowedHosts, boolean allowLoopbackHttp) { this.allowedHosts = allowedHosts; this.allowLoopbackHttp = allowLoopbackHttp; }
    public static Downloader official() { return new Downloader(MOJANG_HOSTS, false); }

    void checkUrl(String url) throws DownloadException {
        URI u = URI.create(url);
        String host = u.getHost();
        boolean loop = allowLoopbackHttp && "http".equals(u.getScheme()) && ("127.0.0.1".equals(host) || "localhost".equals(host));
        if (!loop && !"https".equals(u.getScheme())) throw new DownloadException("refusing non-HTTPS URL: " + url);
        if (host == null || !(allowedHosts.contains(host) || loop && allowedHosts.contains("*loopback*")))
            throw new DownloadException("host not allow-listed: " + host);
    }

    /** sha1 may be null only for the version manifest (no hash is published for it); everything else must be verified. */
    public Path fetch(String url, Path dest, String sha1, long size) throws IOException {
        checkUrl(url);
        if (sha1 != null && Files.isRegularFile(dest) && (size < 0 || Files.size(dest) == size) && sha1Of(dest).equals(sha1)) return dest; // cache hit
        Files.createDirectories(dest.toAbsolutePath().getParent());
        Path tmp = Files.createTempFile(dest.toAbsolutePath().getParent(), ".dl-", ".tmp");
        try {
            requests++;
            HttpResponse<InputStream> r;
            try { r = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(5)).GET().build(), HttpResponse.BodyHandlers.ofInputStream()); }
            catch (IOException e) { throw new DownloadException("cannot reach " + URI.create(url).getHost() + " (" + e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()) + "); check your network/proxy"); }
            if (r.statusCode() != 200) {
                r.body().close();
                throw new DownloadException("HTTP " + r.statusCode() + " for " + url);
            }
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            long n = 0;
            try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(tmp)) {
                byte[] buf = new byte[65536]; int k;
                while ((k = in.read(buf)) != -1) {
                    n += k;
                    if (size >= 0 && n > size) throw new DownloadException("size mismatch for " + url + ": expected " + size + ", received more");
                    md.update(buf, 0, k);
                    out.write(buf, 0, k);
                }
            }
            if (size >= 0 && n != size) throw new DownloadException("size mismatch for " + url + ": expected " + size + " got " + n);
            String got = HexFormat.of().formatHex(md.digest());
            if (sha1 != null && !got.equals(sha1)) throw new DownloadException("SHA-1 mismatch for " + url + ": expected " + sha1 + " got " + got);
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
            return dest;
        } catch (InterruptedException | NoSuchAlgorithmException e) { throw new IOException(e);
        } finally { Files.deleteIfExists(tmp); }
    }

    public static String sha1Of(Path f) throws IOException {
        try (InputStream in = Files.newInputStream(f)) {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] buf = new byte[65536]; int k;
            while ((k = in.read(buf)) > 0) md.update(buf, 0, k);
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) { throw new IOException(e); }
    }
}
