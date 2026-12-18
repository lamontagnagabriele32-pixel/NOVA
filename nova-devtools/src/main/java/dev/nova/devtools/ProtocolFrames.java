package dev.nova.devtools;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** UTF-8 byte framing shared by the local language and debug adapters. */
public final class ProtocolFrames {
    private ProtocolFrames() {}

    public static String read(InputStream input) throws IOException {
        int length = -1;
        StringBuilder header = new StringBuilder();
        for (int i = 0; i < 8192; i++) {
            int b = input.read();
            if (b < 0 && i == 0) return null;
            if (b < 0) throw new EOFException("Incomplete header");
            if (b == '\r') continue;
            if (b != '\n') { header.append((char)b); continue; }
            if (header.isEmpty()) {
                if (length <= 0 || length > 8388608) throw new IOException("Invalid Content-Length");
                byte[] payload = input.readNBytes(length);
                if (payload.length != length) throw new EOFException("Incomplete message");
                return new String(payload, StandardCharsets.UTF_8);
            }
            String[] field = header.toString().split(":", 2);
            if (field.length == 2 && field[0].equalsIgnoreCase("Content-Length")) {
                if (length != -1) throw new IOException("Duplicate length");
                try { length = Integer.parseInt(field[1].trim()); }
                catch (NumberFormatException e) { throw new IOException("Invalid length", e); }
            }
            header.setLength(0);
        }
        throw new IOException("Header too long");
    }

    public static synchronized void write(String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        System.out.write(("Content-Length: " + bytes.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        System.out.write(bytes);
        System.out.flush();
    }
}
