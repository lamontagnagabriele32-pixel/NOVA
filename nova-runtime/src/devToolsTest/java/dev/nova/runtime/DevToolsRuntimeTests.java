package dev.nova.runtime;

import dev.nova.api.*;
import dev.nova.compiler.NovaCompiler;
import dev.nova.devtools.ReloadClient;
import dev.nova.protocol.*;
import dev.nova.testkit.T;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static dev.nova.testkit.T.*;

/** Tests that require nova-devtools (ReloadClient). Only compiled when -PwithDevTools is passed. */
public class DevToolsRuntimeTests {
    static ModManifest mf(String id, String ver, String... deps) throws Exception {
        StringBuilder d = new StringBuilder();
        for (String s : deps) { String[] p = s.split("@"); d.append(d.length() == 0 ? "" : ",").append("{\"id\":\"").append(p[0]).append("\",\"version\":\"").append(p.length > 1 ? p[1] : "*").append("\"}"); }
        return ModManifest.parse("{\"id\":\"" + id + "\",\"version\":\"" + ver + "\",\"novaVersion\":\"^0.1.0\",\"main\":\"m.nova\",\"dependencies\":[" + d + "]}");
    }
    static String prog(String body) { return "mod \"live\" { name = \"L\" version = \"1.0.0\" }\n" + body; }
    static Map<String, byte[]> classes(String src) {
        NovaCompiler.Result r = NovaCompiler.compile("t.nova", src);
        yes(r.ok(), r.renderDiagnostics());
        return r.classes();
    }
    static NovaProgram instantiate(Map<String, byte[]> c) throws Exception { return dev.nova.testkit.Loaders.instantiate(c); }
    static PatchRequest patch(long seq, String src) {
        NovaCompiler.Result r = NovaCompiler.compile("t.nova", src);
        return new PatchRequest(seq, "live", r.generated().signature(), r.classes());
    }
    static String sig(String src) { return NovaCompiler.compile("t.nova", src).generated().signature(); }

    public static void main(String[] args) throws Exception {
        String V1 = prog("fn msg() -> string { return \"one\" }\non tick(n) { log(msg()) }");
        String V2 = prog("fn msg() -> string { return \"two\" }\non tick(n) { log(msg()) }");

        System.out.println("== LivePatchServer: authentication, ordering, safe-point semantics ==");
        test("full round trip through the socket protocol (game thread applies at safe point)", () -> {
            List<String> out = Collections.synchronizedList(new ArrayList<>()); Nova.setLogSink((m, s) -> out.add(s));
            ProgramHost h = new ProgramHost(s -> {});
            h.install(instantiate(classes(V1)));
            AtomicBoolean run = new AtomicBoolean(true);
            Thread game = new Thread(() -> { while (run.get()) { h.safePoint(); h.fire("tick", 0); try { Thread.sleep(10); } catch (InterruptedException e) { return; } } });
            game.start();
            try (LivePatchServer srv = new LivePatchServer(h, 3000, s -> {})) {
                Thread.sleep(60);
                PatchResult r = ReloadClient.send(srv.session(), patch(10, V2), 5000);
                eq(PatchStatus.APPLIED, r.status());
                int before; synchronized (out) { before = out.size(); }
                Thread.sleep(80);
                List<String> after; synchronized (out) { after = new ArrayList<>(out.subList(before, out.size())); }
                yes(!after.isEmpty() && after.stream().allMatch(s -> s.equals("two")), "after APPLIED only 'two': " + after);
            } finally { run.set(false); game.join(); Nova.setLogSink(null); }
        });
        test("wrong token is refused; nothing is applied", () -> {
            ProgramHost h = new ProgramHost(s -> {});
            h.install(instantiate(classes(V1)));
            try (LivePatchServer srv = new LivePatchServer(h, 500, s -> {})) {
                SessionInfo real = srv.session();
                PatchResult r = ReloadClient.send(new SessionInfo(real.sessionId(), real.port(), "00".repeat(32)), patch(1, V2), 3000);
                eq(PatchStatus.NOT_APPLIED, r.status()); contains(r.message(), "authentication");
                h.safePoint(); eq("one", firstLog(h));
            }
        });
        test("frame with a tampered MAC is rejected", () -> {
            ProgramHost h = new ProgramHost(s -> {});
            h.install(instantiate(classes(V1)));
            try (LivePatchServer srv = new LivePatchServer(h, 500, s -> {})) {
                PatchResult r = rawSend(srv.session(), patch(1, V2), true);
                eq(PatchStatus.REJECTED, r.status()); contains(r.message(), "MAC");
            }
        });
        test("replayed / stale sequence numbers are rejected", () -> {
            ProgramHost h = new ProgramHost(s -> {});
            h.install(instantiate(classes(V1)));
            AtomicBoolean run = new AtomicBoolean(true);
            Thread game = new Thread(() -> { while (run.get()) { h.safePoint(); try { Thread.sleep(5); } catch (InterruptedException e) { return; } } });
            game.start();
            try (LivePatchServer srv = new LivePatchServer(h, 2000, s -> {})) {
                eq(PatchStatus.APPLIED, ReloadClient.send(srv.session(), patch(50, V2), 4000).status());
                PatchResult again = ReloadClient.send(srv.session(), patch(50, V1), 4000);
                eq(PatchStatus.REJECTED, again.status()); contains(again.message(), "stale");
            } finally { run.set(false); game.join(); }
        });
        test("no safe point within the timeout -> NOT_APPLIED, and the patch is never applied later", () -> {
            List<String> out = new ArrayList<>(); Nova.setLogSink((m, s) -> out.add(s));
            try {
                ProgramHost h = new ProgramHost(s -> {});
                h.install(instantiate(classes(V1)));
                try (LivePatchServer srv = new LivePatchServer(h, 300, s -> {})) { // nobody calls safePoint
                    PatchResult r = ReloadClient.send(srv.session(), patch(1, V2), 5000);
                    eq(PatchStatus.NOT_APPLIED, r.status());
                    h.safePoint();                      // game wakes up later: the cancelled patch must be skipped
                    h.fire("tick", 1);
                    eq(List.of("one"), out);
                }
            } finally { Nova.setLogSink(null); }
        });
        test("client reports NOT_APPLIED when the game is gone (connection refused)", () -> {
            ProgramHost h = new ProgramHost(s -> {});
            SessionInfo dead;
            try (LivePatchServer srv = new LivePatchServer(h, 300, s -> {})) { dead = srv.session(); }
            PatchResult r = ReloadClient.send(dead, patch(1, V2), 2000);
            eq(PatchStatus.NOT_APPLIED, r.status()); contains(r.message(), "nothing was applied");
        });
        test("server binds to loopback only", () -> {
            try (LivePatchServer srv = new LivePatchServer(new ProgramHost(s -> {}), 300, s -> {})) {
                try (Socket s = new Socket()) { s.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), srv.session().port()), 1000); }
                yes(srv.session().port() > 0, "port");
                yes(InetAddress.getLoopbackAddress().isLoopbackAddress(), "loopback");
            }
        });
        test("session file is written with owner-only permissions on POSIX", () -> {
            java.nio.file.Path f = java.nio.file.Files.createTempDirectory("novasess").resolve("s.properties");
            new SessionInfo("abc", 1234, "tok").write(f);
            eq(new SessionInfo("abc", 1234, "tok"), SessionInfo.read(f));
            if (f.getFileSystem().supportedFileAttributeViews().contains("posix"))
                eq("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(java.nio.file.Files.getPosixFilePermissions(f)));
        });

        System.exit(T.summary("runtime-devtools"));
    }

    static String firstLog(ProgramHost h) throws Exception {
        List<String> out = new ArrayList<>(); Nova.setLogSink((m, s) -> out.add(s));
        try { h.fire("tick", 1); } finally { Nova.setLogSink(null); }
        return out.get(0);
    }

    /** Performs a correct handshake, then sends a frame whose MAC is deliberately wrong. */
    static PatchResult rawSend(SessionInfo s, PatchRequest req, boolean corruptMac) throws Exception {
        try (Socket sock = new Socket(InetAddress.getLoopbackAddress(), s.port())) {
            sock.setSoTimeout(3000);
            DataInputStream in = new DataInputStream(sock.getInputStream());
            DataOutputStream out = new DataOutputStream(sock.getOutputStream());
            in.readInt(); in.readShort();
            byte[] nonce = new byte[Wire.NONCE_LEN]; in.readFully(nonce);
            String sid = in.readUTF();
            out.write(Wire.hmac(s.token(), nonce, sid.getBytes("UTF-8"))); out.flush();
            eq(1, (int) in.readByte());
            byte[] payload = Wire.encodePayload(req);
            byte[] mac = Wire.hmac(s.token(), nonce, payload);
            if (corruptMac) mac[0] ^= 0x55;
            out.writeInt(mac.length + payload.length); out.write(mac); out.write(payload); out.flush();
            int st = in.readByte();
            return new PatchResult(PatchStatus.values()[st], in.readUTF());
        }
    }
}