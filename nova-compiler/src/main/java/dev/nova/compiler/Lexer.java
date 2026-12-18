package dev.nova.compiler;

import java.util.*;

public final class Lexer {
    public static final Set<String> KEYWORDS = Set.of("mod", "fn", "on", "command", "item", "block", "creative_tab", "recipe", "entity", "block_entity", "loot_table", "tag", "fluid", "particle", "sound", "dimension", "biome", "effect", "enchantment", "let", "var",
            "if", "else", "while", "for", "in", "return", "true", "false", "import",
            "List", "Map", "Set", "module", "export", "open");
    private static final String[] SYMBOLS2 = {"->", "==", "!=", "<=", ">=", "&&", "||"};
    private static final String SYMBOLS1 = "(){},.:;=+-*/%<>!";

    private final String src, file;
    private final List<Diagnostic> diags;
    private final boolean trivia;
    private int i = 0, line = 1, col = 1;

    public Lexer(String file, String src, List<Diagnostic> diags, boolean keepTrivia) {
        this.file = file; this.src = src; this.diags = diags; this.trivia = keepTrivia;
    }

    public List<Token> lex() {
        List<Token> out = new ArrayList<>();
        while (i < src.length()) {
            char c = src.charAt(i);
            int l = line, cl = col, start = i;
            if (c == '\n' || c == ' ' || c == '\t' || c == '\r') {
                while (i < src.length() && " \t\r\n".indexOf(src.charAt(i)) >= 0) adv();
                if (trivia) out.add(new Token(TokenKind.WHITESPACE, src.substring(start, i), null, l, cl, start));
            } else if (c == '/' && peek(1) == '/') {
                while (i < src.length() && src.charAt(i) != '\n') adv();
                if (trivia) out.add(new Token(TokenKind.COMMENT, src.substring(start, i), null, l, cl, start));
            } else if (c == '/' && peek(1) == '*') {
                adv(); adv();
                boolean closed = false;
                while (i < src.length()) {
                    if (src.charAt(i) == '*' && peek(1) == '/') { adv(); adv(); closed = true; break; }
                    adv();
                }
                if (!closed) err("NOVA1002", "unterminated block comment", "add '*/' to close the comment", l, cl, 2);
                if (trivia) out.add(new Token(TokenKind.COMMENT, src.substring(start, i), null, l, cl, start));
            } else if (Character.isLetter(c) || c == '_') {
                while (i < src.length() && (Character.isLetterOrDigit(src.charAt(i)) || src.charAt(i) == '_')) adv();
                String t = src.substring(start, i);
                out.add(new Token(KEYWORDS.contains(t) ? TokenKind.KEYWORD : TokenKind.IDENT, t, t, l, cl, start));
            } else if (c >= '0' && c <= '9') {
                while (i < src.length() && Character.isDigit(src.charAt(i))) adv();
                boolean fl = false;
                if (i < src.length() && src.charAt(i) == '.' && Character.isDigit(peek(1))) {
                    fl = true; adv();
                    while (i < src.length() && Character.isDigit(src.charAt(i))) adv();
                }
                String t = src.substring(start, i);
                out.add(new Token(fl ? TokenKind.FLOAT : TokenKind.INT, t, t, l, cl, start));
            } else if (c == '"') {
                out.add(string(l, cl, start));
            } else {
                String two = i + 1 < src.length() ? src.substring(i, i + 2) : "";
                boolean matched = false;
                for (String s : SYMBOLS2) if (s.equals(two)) { adv(); adv(); out.add(new Token(TokenKind.SYMBOL, s, s, l, cl, start)); matched = true; break; }
                if (matched) continue;
                if (SYMBOLS1.indexOf(c) >= 0) { adv(); out.add(new Token(TokenKind.SYMBOL, String.valueOf(c), String.valueOf(c), l, cl, start)); }
                else {
                    adv();
                    err("NOVA1001", "unexpected character '" + c + "'", "remove it or put it inside a string", l, cl, 1);
                    out.add(new Token(TokenKind.BAD, String.valueOf(c), String.valueOf(c), l, cl, start));
                }
            }
        }
        out.add(new Token(TokenKind.EOF, "", "", line, col, src.length()));
        return out;
    }

    private Token string(int l, int cl, int start) {
        adv(); // opening quote
        StringBuilder sb = new StringBuilder();
        boolean closed = false;
        while (i < src.length()) {
            char c = src.charAt(i);
            if (c == '\n') break;
            if (c == '"') { adv(); closed = true; break; }
            if (c == '\\') {
                int el = line, ec = col;
                adv();
                if (i >= src.length()) break;
                char e = src.charAt(i); adv();
                switch (e) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r' -> sb.append('\r');
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    default -> err("NOVA1004", "unknown escape sequence '\\" + e + "'", "supported escapes: \\n \\t \\r \\\" \\\\", el, ec, 2);
                }
            } else { sb.append(c); adv(); }
        }
        if (!closed) err("NOVA1003", "unterminated string literal", "add a closing '\"' on the same line", l, cl, Math.max(1, i - start));
        return new Token(TokenKind.STRING, src.substring(start, i), sb.toString(), l, cl, start);
    }

    private char peek(int n) { return i + n < src.length() ? src.charAt(i + n) : '\0'; }
    private void adv() { if (src.charAt(i) == '\n') { line++; col = 1; } else col++; i++; }
    private void err(String code, String msg, String hint, int l, int c, int len) {
        diags.add(Diagnostic.error(code, msg, hint, file, l, c, len));
    }
}
