package dev.nova.compiler;

import java.util.List;

public record Diagnostic(Severity severity, String code, String message, String hint,
                         String file, int line, int col, int length) {
    public enum Severity { ERROR, WARNING }

    public static Diagnostic error(String code, String msg, String hint, String file, int line, int col, int len) {
        return new Diagnostic(Severity.ERROR, code, msg, hint, file, line, col, len);
    }

    /** rustc-style rendering with source context and caret. */
    public String render(String source) {
        StringBuilder sb = new StringBuilder();
        sb.append(severity == Severity.ERROR ? "error" : "warning").append('[').append(code).append("]: ").append(message).append('\n');
        sb.append("  --> ").append(file).append(':').append(line).append(':').append(col).append('\n');
        if (source != null && line >= 1) {
            String[] lines = source.split("\r?\n", -1);
            if (line <= lines.length) {
                String num = Integer.toString(line), pad = " ".repeat(num.length());
                sb.append(pad).append(" |\n");
                sb.append(num).append(" | ").append(lines[line - 1]).append('\n');
                sb.append(pad).append(" | ").append(" ".repeat(Math.max(0, col - 1))).append("^".repeat(Math.max(1, length))).append('\n');
            }
        }
        if (hint != null && !hint.isEmpty()) sb.append("  = help: ").append(hint).append('\n');
        return sb.toString();
    }

    public static boolean hasErrors(List<Diagnostic> ds) {
        for (Diagnostic d : ds) if (d.severity == Severity.ERROR) return true;
        return false;
    }
}
