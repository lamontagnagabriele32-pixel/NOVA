package dev.nova.protocol;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Wire format of the live-reload protocol (version 1).
 * Handshake: server sends MAGIC, version, nonce(16), sessionId; client answers HMAC(token, nonce||sessionId); server sends 1 byte (1=ok).
 * Then repeated frames: int length, body = mac(32) || payload; mac = HMAC(token, nonce||payload).
 * Reply: byte status ordinal, UTF message.
 */
public final class Wire {
    public static final int MAGIC = 0x4E4F5641; // "NOVA"
    public static final short VERSION = 1;
    public static final int NONCE_LEN = 16;
    public static final int MAC_LEN = 32;
    public static final int MAX_FRAME = 8 * 1024 * 1024;
    public static final int MAX_CLASSES = 2048;

    private Wire() {}

    public static byte[] hmac(String token, byte[]... parts) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(token.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            for (byte[] p : parts) m.update(p);
            return m.doFinal();
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    public static boolean macEquals(byte[] a, byte[] b) { return MessageDigest.isEqual(a, b); }

    public static byte[] encodePayload(PatchRequest r) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(bo);
        o.writeLong(r.seq());
        o.writeUTF(r.modId());
        o.writeUTF(r.signature().length() > 20000 ? r.signature().substring(0, 20000) : r.signature());
        o.writeInt(r.classes().size());
        for (Map.Entry<String, byte[]> e : r.classes().entrySet()) {
            o.writeUTF(e.getKey());
            o.writeInt(e.getValue().length);
            o.write(e.getValue());
        }
        return bo.toByteArray();
    }

    public static PatchRequest decodePayload(byte[] payload) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
        long seq = in.readLong();
        String mod = in.readUTF();
        String sig = in.readUTF();
        int n = in.readInt();
        if (n < 0 || n > MAX_CLASSES) throw new IOException("Invalid class count: " + n);
        Map<String, byte[]> classes = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            String name = in.readUTF();
            int len = in.readInt();
            if (len < 0 || len > in.available()) throw new IOException("Invalid class length for " + name);
            byte[] b = new byte[len];
            in.readFully(b);
            classes.put(name, b);
        }
        if (in.available() != 0) throw new IOException("Trailing bytes in payload");
        return new PatchRequest(seq, mod, sig, classes);
    }

    public static byte[] concat(byte[] a, byte[] b) {
        byte[] r = new byte[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }
}
