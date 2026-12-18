package dev.nova.compiler;

import java.util.*;

/** Public facade of the compiler: source text in, diagnostics + JVM classes out. */
public final class NovaCompiler {
    public record Result(String file, String source, List<Diagnostic> diagnostics, Ast.Program program,
                         JavaBackend.Generated generated, Map<String, byte[]> classes) {
        public boolean ok() { return !Diagnostic.hasErrors(diagnostics); }
        public String renderDiagnostics() {
            StringBuilder sb = new StringBuilder();
            for (Diagnostic d : diagnostics) sb.append(d.render(source)).append('\n');
            return sb.toString();
        }
    }

    private NovaCompiler() {}

    /** Lex, parse and type-check only (no JVM code generation). Used by IDE tooling. */
    public static Result check(String file, String source) { return run(file, source, false); }

    /** Full pipeline: check, then generate Java and compile it to class files. */
    public static Result compile(String file, String source) { return run(file, source, true); }

    private static Result run(String file, String source, boolean generate) {
        List<Diagnostic> diags = new ArrayList<>();
        List<Token> toks = new Lexer(file, source, diags, false).lex();
        toks.removeIf(t -> t.kind() == TokenKind.BAD); // already reported by the lexer; avoid cascading parser errors
        Ast.Program prog = new Parser(file, toks, diags).parse();
        boolean syntaxErrors = Diagnostic.hasErrors(diags);
        if (!syntaxErrors) new Checker(file, diags).check(prog); // semantic analysis only on a syntactically valid tree
        if (Diagnostic.hasErrors(diags) || !generate) return new Result(file, source, diags, prog, null, Map.of());

        JavaBackend.Generated g = JavaBackend.generate(prog);
        InMemoryCompiler.Result r = InMemoryCompiler.compile(g.className(), g.source());
        if (!r.ok()) {
            diags.add(Diagnostic.error("NOVA9001", "internal error: generated Java did not compile (this is a Nova compiler bug)\n" + r.messages(),
                    "please report it with your .nova file", file, 1, 1, 1));
            return new Result(file, source, diags, prog, g, Map.of());
        }
        return new Result(file, source, diags, prog, g, r.classes());
    }
}
