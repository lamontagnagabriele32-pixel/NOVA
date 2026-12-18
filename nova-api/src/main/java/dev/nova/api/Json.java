package dev.nova.api;

import java.util.*;

/** Minimal strict JSON parser (objects, arrays, strings, numbers, booleans, null) for manifests. */
public final class Json {
    public static final class JsonException extends RuntimeException { public JsonException(String m) { super(m); } }
    private final String s; private int i = 0;
    private Json(String s) { this.s = s; }

    public static Object parse(String text) {
        Json j = new Json(text);
        j.ws();
        Object v = j.value();
        j.ws();
        if (j.i != j.s.length()) throw j.err("unexpected trailing content");
        return v;
    }

    private int depth;
    private Object value() {
        if (++depth > 128) throw err("nesting limit exceeded");
        try { return readValue(); } finally { depth--; }
    }
    private Object readValue() {
        if (i >= s.length()) throw err("unexpected end of input");
        char c = s.charAt(i);
        if (c == '{') return object();
        if (c == '[') return array();
        if (c == '"') return string();
        if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
        if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
        if (s.startsWith("null", i)) { i += 4; return null; }
        if (c == '-' || Character.isDigit(c)) {
            int st = i; i++;
            while (i < s.length() && "0123456789.eE+-".indexOf(s.charAt(i)) >= 0) i++;
            String number = s.substring(st, i);
            if (!number.matches("-?(0|[1-9][0-9]*)([.][0-9]+)?([eE][+-]?[0-9]+)?")) throw err("bad number");
            try { double parsed = Double.parseDouble(number);
                if (!Double.isFinite(parsed)) throw err("number out of range");
                return parsed; } catch (NumberFormatException e) { throw err("bad number"); }
        }
        throw err("unexpected character '" + c + "'");
    }
    private Map<String, Object> object() {
        Map<String, Object> m = new LinkedHashMap<>();
        i++; ws();
        if (peek('}')) { i++; return m; }
        while (true) {
            ws();
            if (!peek('"')) throw err("expected a string key");
            String k = string(); ws();
            if (!peek(':')) throw err("expected ':'"); i++; ws();
            if (m.containsKey(k)) throw err("duplicate key '" + k + "'");
            m.put(k, value()); ws();
            if (peek(',')) { i++; continue; }
            if (peek('}')) { i++; return m; }
            throw err("expected ',' or '}'");
        }
    }
    private List<Object> array() {
        List<Object> l = new ArrayList<>();
        i++; ws();
        if (peek(']')) { i++; return l; }
        while (true) {
            ws(); l.add(value()); ws();
            if (peek(',')) { i++; continue; }
            if (peek(']')) { i++; return l; }
            throw err("expected ',' or ']'");
        }
    }
    private String string() {
        StringBuilder sb = new StringBuilder(); i++;
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '"') return sb.toString();
            if (c == '\\') {
                if (i >= s.length()) break;
                char e = s.charAt(i++);
                switch (e) {
                    case 'n' -> sb.append('\n'); case 't' -> sb.append('\t'); case 'r' -> sb.append('\r');
                    case 'b' -> sb.append('\b'); case 'f' -> sb.append('\f');
                    case '"', '\\', '/' -> sb.append(e);
                    case 'u' -> {
                        if (i + 4 > s.length()) throw err("bad unicode escape");
                        try { sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); } catch (NumberFormatException x) { throw err("bad unicode escape"); }
                        i += 4;
                    }
                    default -> throw err("bad escape '\\" + e + "'");
                }
            } else if (c < 32) throw err("unescaped control character");
            else sb.append(c);
        }
        throw err("unterminated string");
    }
    private boolean peek(char c) { return i < s.length() && s.charAt(i) == c; }
    private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
    private JsonException err(String m) {
        int line = 1, col = 1;
        for (int k = 0; k < Math.min(i, s.length()); k++) { if (s.charAt(k) == '\n') { line++; col = 1; } else col++; }
        return new JsonException(m + " at " + line + ":" + col);
    }
}