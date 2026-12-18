package dev.nova.runtime;

import dev.nova.api.ProgramHost;
import dev.nova.protocol.*;
import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Local control endpoint of the client. Binds to loopback only. Every connection must prove knowledge of the
 * session token (HMAC challenge-response) and every frame carries an HMAC; sequence numbers must increase.
 * A patch is acknowledged APPLIED only after the host applied it at a safe point.
 */
public final class LivePatchServer implements AutoCloseable {
    private final ProgramHost host;
    private final String sessionId, token;
    private final ServerSocket server;
    private final ExecutorService pool = Executors.newFixedThreadPool(4, r -> { Thread t = new Thread(r, "nova-reload"); t.setDaemon(true); return t; });
    private final AtomicLong lastSeq = new AtomicLong(-1);
    private final long applyTimeoutMs;
    private final java.util.function.Consumer<String> log;
    private volatile boolean closed;

    public LivePatchServer(ProgramHost host, long applyTimeoutMs, java.util.function.Consumer<String> log) throws IOException {
        this.host = host; this.applyTimeoutMs = applyTimeoutMs; this.log = log;
        SecureRandom rnd = new SecureRandom();
        byte[] t = new byte[32], s = new byte[8];
        rnd.nextBytes(t); rnd.nextBytes(s);
        this.token = HexFormat.of().formatHex(t);
        this.sessionId = HexFormat.of().formatHex(s);
        this.server = new ServerSocket(0, 8, InetAddress.getLoopbackAddress());
        Thread acc = new Thread(this::acceptLoop, "nova-reload-accept");
        acc.setDaemon(true); acc.start();
    }

    public SessionInfo session() { return new SessionInfo(sessionId, server.getLocalPort(), token); }

    private void acceptLoop() {
        while (!closed) {
            try { Socket s = server.accept(); pool.execute(() -> handle(s)); }
            catch (IOException e) { if (!closed) log.accept("[reload] accept failed: " + e); }
            catch (RejectedExecutionException e) { /* shutting down */ }
        }
    }

    private void handle(Socket sock) {
        try (sock) {
            sock.setSoTimeout(10_000);
            DataInputStream in = new DataInputStream(new BufferedInputStream(sock.getInputStream()));
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(sock.getOutputStream()));
            byte[] nonce = new byte[Wire.NONCE_LEN];
            new SecureRandom().nextBytes(nonce);
            byte[] sid = sessionId.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            out.writeInt(Wire.MAGIC); out.writeShort(Wire.VERSION); out.write(nonce); out.writeUTF(sessionId); out.flush();

            byte[] proof = new byte[Wire.MAC_LEN];
            in.readFully(proof);
            boolean ok = Wire.macEquals(proof, Wire.hmac(token, nonce, sid));
            out.writeByte(ok ? 1 : 0); out.flush();
            if (!ok) { log.accept("[reload] rejected a connection: bad handshake proof"); Thread.sleep(200); return; }

            while (true) {
                int len;
                try { len = in.readInt(); } catch (EOFException eof) { return; }
                if (len <= Wire.MAC_LEN || len > Wire.MAX_FRAME + Wire.MAC_LEN) { reply(out, PatchStatus.REJECTED, "invalid frame length"); return; }
                byte[] body = new byte[len];
                in.readFully(body);
                byte[] mac = java.util.Arrays.copyOfRange(body, 0, Wire.MAC_LEN);
                byte[] payload = java.util.Arrays.copyOfRange(body, Wire.MAC_LEN, len);
                if (!Wire.macEquals(mac, Wire.hmac(token, nonce, payload))) { reply(out, PatchStatus.REJECTED, "authentication failed (bad frame MAC)"); log.accept("[reload] frame with bad MAC dropped"); return; }
                PatchRequest req;
                try { req = Wire.decodePayload(payload); } catch (IOException e) { reply(out, PatchStatus.REJECTED, "malformed patch: " + e.getMessage()); return; }
                long prev = lastSeq.get();
                if (req.seq() <= prev || !lastSeq.compareAndSet(prev, req.seq())) { reply(out, PatchStatus.REJECTED, "stale or replayed sequence number"); continue; }

                ProgramHost.Pending pending = host.submitPatch(req);
                PatchResult r;
                try { r = pending.future().get(applyTimeoutMs, TimeUnit.MILLISECONDS); }
                catch (TimeoutException e) {
                    r = pending.cancel() ? new PatchResult(PatchStatus.NOT_APPLIED, "the game did not reach a safe point within " + applyTimeoutMs + " ms; nothing was applied")
                                         : pending.future().get();
                }
                reply(out, r.status(), r.message());
            }
        } catch (Exception e) {
            if (!closed) log.accept("[reload] connection error: " + e);
        }
    }

    private static void reply(DataOutputStream out, PatchStatus s, String msg) throws IOException {
        out.writeByte(s.ordinal());
        String m = msg.length() > 20000 ? msg.substring(0, 20000) : msg;
        out.writeUTF(m);
        out.flush();
    }

    @Override public void close() {
        closed = true;
        try { server.close(); } catch (IOException ignored) {}
        pool.shutdownNow();
    }
}
