package dev.nova.devtools;

import dev.nova.protocol.*;
import java.io.*;
import java.net.*;

/** IDE/CLI side of the live-reload protocol. Never reports success unless the game replied APPLIED. */
public final class ReloadClient {
    private ReloadClient() {}

    public static PatchResult send(SessionInfo s, PatchRequest req, int timeoutMs) {
        try (Socket sock = new Socket()) {
            sock.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), s.port()), 3000);
            sock.setSoTimeout(timeoutMs);
            DataInputStream in = new DataInputStream(new BufferedInputStream(sock.getInputStream()));
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(sock.getOutputStream()));
            if (in.readInt() != Wire.MAGIC) return notApplied("the endpoint is not a Nova client (bad magic)");
            short ver = in.readShort();
            if (ver != Wire.VERSION) return notApplied("unsupported protocol version " + ver);
            byte[] nonce = new byte[Wire.NONCE_LEN];
            in.readFully(nonce);
            String sid = in.readUTF();
            if (!sid.equals(s.sessionId())) return notApplied("session mismatch: the running client is a different session than " + s.sessionId() + " (stale session file?)");
            out.write(Wire.hmac(s.token(), nonce, sid.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            out.flush();
            if (in.readByte() != 1) return notApplied("authentication was refused by the client");

            byte[] payload = Wire.encodePayload(req);
            if (payload.length > Wire.MAX_FRAME) return notApplied("patch too large (" + payload.length + " bytes)");
            byte[] mac = Wire.hmac(s.token(), nonce, payload);
            out.writeInt(mac.length + payload.length);
            out.write(mac); out.write(payload); out.flush();

            int st = in.readByte();
            String msg = in.readUTF();
            if (st < 0 || st >= PatchStatus.values().length) return notApplied("invalid reply from client");
            return new PatchResult(PatchStatus.values()[st], msg);
        } catch (SocketTimeoutException e) {
            return notApplied("timed out waiting for the client; the update must be treated as NOT applied");
        } catch (IOException e) {
            return notApplied("cannot reach the client (" + e.getClass().getSimpleName() + ": " + e.getMessage() + "); nothing was applied");
        }
    }

    private static PatchResult notApplied(String m) { return new PatchResult(PatchStatus.NOT_APPLIED, m); }
}
