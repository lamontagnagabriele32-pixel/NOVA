package dev.nova.protocol;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Properties;

/** Connection data written by the client (host) and read by the IDE/CLI. Contains the secret token. */
public record SessionInfo(String sessionId, int port, String token) {

    public void write(Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Properties p = new Properties();
        p.setProperty("sessionId", sessionId);
        p.setProperty("port", Integer.toString(port));
        p.setProperty("token", token);
        Files.deleteIfExists(file);
        try {
            Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } catch (UnsupportedOperationException e) {
            Files.createFile(file); // non-POSIX (Windows): relies on the user profile ACLs
        }
        try (Writer w = Files.newBufferedWriter(file)) { p.store(w, "Nova live-reload session - SECRET, do not share"); }
    }

    public static SessionInfo read(Path file) throws IOException {
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file)) { p.load(r); }
        String id = p.getProperty("sessionId"), port = p.getProperty("port"), tok = p.getProperty("token");
        if (id == null || port == null || tok == null) throw new IOException("Corrupt session file: " + file);
        return new SessionInfo(id, Integer.parseInt(port), tok);
    }
}
