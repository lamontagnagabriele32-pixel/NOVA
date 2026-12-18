package dev.nova.compiler;

/** value: decoded string for STRING tokens, otherwise the raw text. */
public record Token(TokenKind kind, String text, String value, int line, int col, int offset) {
    public int length() { return text.length(); }
    public boolean is(String s) { return (kind == TokenKind.SYMBOL || kind == TokenKind.KEYWORD) && text.equals(s); }
}
