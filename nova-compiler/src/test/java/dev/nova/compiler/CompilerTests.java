package dev.nova.compiler;

import dev.nova.api.*;
import dev.nova.testkit.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
import static dev.nova.testkit.T.*;

public class CompilerTests {
    static final String HDR = "mod \"tm\" { name = \"T\" version = \"1.0.0\" }\n";

    static class FakePlayer implements NovaPlayer {
        final List<String> chat = new ArrayList<>(); double health = 10;
        public String name() { return "Steve"; }
        public double health() { return health; }
        public void sendMessage(String m) { chat.add(m); }
        public void heal(double a) { health += a; }
    }

    static List<String> codes(String src) {
        return NovaCompiler.check("t.nova", src).diagnostics().stream().map(Diagnostic::code).collect(Collectors.toList());
    }
    static NovaProgram load(String src) throws Exception {
        NovaCompiler.Result r = NovaCompiler.compile("t.nova", src);
        yes(r.ok(), "compile failed:\n" + r.renderDiagnostics());
        return Loaders.instantiate(r.classes());
    }
    /** Runs the tick handler once and returns everything logged. */
    static List<String> runTick(String src) throws Exception {
        List<String> out = new ArrayList<>();
        Nova.setLogSink((m, s) -> out.add(s));
        try { load(src).dispatch("tick", new Object[]{1}); } finally { Nova.setLogSink(null); }
        return out;
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args.length > 0 ? args[0] : ".");

        System.out.println("== Lexer ==");
        test("tokens, keywords, symbols and positions", () -> {
            List<Diagnostic> d = new ArrayList<>();
            List<Token> t = new Lexer("f", "let x = 12 >= 3.5", d, false).lex();
            eq(TokenKind.KEYWORD, t.get(0).kind()); eq(TokenKind.IDENT, t.get(1).kind());
            eq(">=", t.get(4).text()); eq(TokenKind.FLOAT, t.get(5).kind()); eq(TokenKind.EOF, t.get(6).kind());
            eq(1, t.get(1).line()); eq(5, t.get(1).col()); yes(d.isEmpty(), "no diagnostics");
        });
        test("string escapes are decoded", () -> {
            List<Diagnostic> d = new ArrayList<>();
            List<Token> t = new Lexer("f", "\"a\\n\\\"b\\\\\"", d, false).lex();
            eq("a\n\"b\\", t.get(0).value());
        });
        test("unterminated string -> NOVA1003 with position", () -> {
            List<Diagnostic> d = new ArrayList<>();
            new Lexer("f", "\n  \"abc", d, false).lex();
            eq("NOVA1003", d.get(0).code()); eq(2, d.get(0).line()); eq(3, d.get(0).col());
        });
        test("unexpected character -> NOVA1001", () -> eq(List.of("NOVA1001"), codes("mod \"tm\" { } @")));
        test("comments are skipped, unterminated block comment reported", () -> {
            yes(!codes(HDR + "// c\n/* d */").contains("NOVA1002"), "ok comments");
            yes(codes(HDR + "/* open").contains("NOVA1002"), "unterminated");
        });

        System.out.println("== Parser ==");
        test("operator precedence (1 + 2 * 3 == 7, parentheses override)", () ->
            eq(List.of("7", "9", "true"), runTick(HDR + "on tick(n) { log(\"\" + (1 + 2 * 3)) log(\"\" + ((1 + 2) * 3)) log(\"\" + (1 + 2 * 3 == 7 && !(2 > 3))) }")));
        test("missing closing brace -> NOVA1015", () -> yes(codes(HDR + "fn f() { ").contains("NOVA1015"), "NOVA1015"));
        test("imports are metadata and warn about unavailable symbols", () -> {
            var result = NovaCompiler.check("t.nova", "import foo\n" + HDR);
            yes(result.ok(), result.renderDiagnostics());
            eq(List.of("NOVA2074"), codes("import foo\n" + HDR));
        });
        test("generated collection loop and string methods execute together", () -> {
            eq(List.of("sum 7"), runTick(HDR + """
                    on tick(n) {
                        let values = list()
                        values.add(3)
                        values.add(4)
                        var total = 0
                        for (var value in values) {
                            total = total + value
                        }
                        log(" SUM ".trim().to_lower() + " " + total)
                    }
                    """));
        });
        test("parser recovers and reports errors in several declarations", () -> {
            List<String> c = codes(HDR + "fn a( { }\nfn b() { let = 1 }\non tick(n) { }");
            yes(c.stream().filter(x -> x.startsWith("NOVA1")).count() >= 2, "expected >=2 syntax errors, got " + c);
        });
        test("expression statements without effect are rejected (NOVA1031)", () -> yes(codes(HDR + "on tick(n) { n + 1 }").contains("NOVA1031"), "NOVA1031"));
        test("int literal out of range -> NOVA1033", () -> yes(codes(HDR + "on tick(n) { let x = 3000000000 }").contains("NOVA1033"), "NOVA1033"));

        System.out.println("== Semantic analysis ==");
        test("valid program has no diagnostics", () -> eq(List.of(), codes(HDR + "fn f(a: int) -> int { return a + 1 }")));
        test("missing mod declaration -> NOVA2001", () -> yes(codes("fn f() { }").contains("NOVA2001"), "NOVA2001"));
        test("undefined variable with 'did you mean' suggestion", () -> {
            NovaCompiler.Result r = NovaCompiler.check("t.nova", HDR + "on player_join(player) { plyer.heal(1) }");
            Diagnostic d = r.diagnostics().get(0);
            eq("NOVA2012", d.code()); contains(d.hint(), "player");
            contains(d.render(r.source()), "^^^^^"); // caret under 'plyer'
        });
        test("type mismatch in let / argument / return (NOVA2042)", () -> {
            yes(codes(HDR + "on tick(n) { let s: string = 5 }").contains("NOVA2042"), "let");
            yes(codes(HDR + "on player_join(p) { p.send_message(5) }").contains("NOVA2042"), "arg");
            yes(codes(HDR + "fn f() -> int { return \"x\" }").contains("NOVA2042"), "ret");
        });
        test("int widens to float, float does not narrow to int", () -> {
            eq(List.of(), codes(HDR + "fn f() -> float { return 1 }"));
            yes(codes(HDR + "fn f() -> int { return 1.5 }").contains("NOVA2042"), "narrowing");
        });
        test("assignment to 'let' variable -> NOVA2020, 'var' is fine", () -> {
            yes(codes(HDR + "on tick(n) { let a = 1 a = 2 }").contains("NOVA2020"), "let");
            eq(List.of(), codes(HDR + "on tick(n) { var a = 1 a = 2 }"));
        });
        test("shadowing is rejected -> NOVA2021", () -> yes(codes(HDR + "on tick(n) { let n = 1 }").contains("NOVA2021"), "NOVA2021"));
        test("wrong argument count -> NOVA2040; unknown function -> NOVA2013", () -> {
            yes(codes(HDR + "fn f(a: int) { } on tick(n) { f() }").contains("NOVA2040"), "arity");
            yes(codes(HDR + "on tick(n) { nope() }").contains("NOVA2013"), "unknown fn");
        });
        test("non-bool condition -> NOVA2060", () -> yes(codes(HDR + "on tick(n) { if n { } }").contains("NOVA2060"), "NOVA2060"));
        test("missing return on some path -> NOVA2053; if/else both returning is fine", () -> {
            yes(codes(HDR + "fn f(a: int) -> int { if a > 0 { return 1 } }").contains("NOVA2053"), "missing");
            eq(List.of(), codes(HDR + "fn f(a: int) -> int { if a > 0 { return 1 } else { return 2 } }"));
        });
        test("unreachable code after return -> NOVA2052", () -> yes(codes(HDR + "fn f() -> int { return 1 log(\"x\") }").contains("NOVA2052"), "NOVA2052"));
        test("void call used as a value -> NOVA2041", () -> yes(codes(HDR + "on tick(n) { let x = log(\"a\") }").contains("NOVA2041"), "NOVA2041"));
        test("unknown event -> NOVA2031 with suggestion; wrong arity -> NOVA2030", () -> {
            NovaCompiler.Result r = NovaCompiler.check("t", HDR + "on player_joyn(p) { }");
            eq("NOVA2031", r.diagnostics().get(0).code()); contains(r.diagnostics().get(0).hint(), "player_join");
            yes(codes(HDR + "on tick() { }").contains("NOVA2030"), "arity");
        });
        test("unknown Player member -> NOVA2044", () -> yes(codes(HDR + "on player_join(p) { p.fly() }").contains("NOVA2044"), "NOVA2044"));
        test("item/block property validation", () -> {
            yes(codes(HDR + "item r { name = \"R\" rarity = shiny }").contains("NOVA2061"), "rarity");
            yes(codes(HDR + "item r { name = \"R\" stack_size = 99 }").contains("NOVA2062"), "range");
            yes(codes(HDR + "item r { }").contains("NOVA2009"), "required");
            yes(codes(HDR + "item r { name = \"R\" colour = 1 }").contains("NOVA2003"), "unknown prop");
            yes(codes(HDR + "item r { name = \"R\" } item r { name = \"S\" }").contains("NOVA2011"), "duplicate");
            yes(codes(HDR + "block b { name = \"B\" light_level = 16 }").contains("NOVA2062"), "light range");
        });
        test("command needs description and exactly one execute(player)", () -> {
            yes(codes(HDR + "command \"c\" { execute(p) { } }").contains("NOVA2009"), "description");
            yes(codes(HDR + "command \"c\" { description = \"d\" }").contains("NOVA2032"), "execute");
        });
        test("diagnostic rendering shows file:line:col, source line and help", () -> {
            NovaCompiler.Result r = NovaCompiler.check("src/a.nova", HDR + "fn f() -> int {\n    return \"x\"\n}");
            String text = r.renderDiagnostics();
            contains(text, "error[NOVA2042]"); contains(text, "src/a.nova:3:12"); contains(text, "return \"x\"");
        });

        System.out.println("== Code generation (programs are compiled AND executed) ==");
        test("arithmetic: int division, float division, modulo", () ->
            eq(List.of("3", "3.5", "1"), runTick(HDR + "on tick(n) { log(\"\" + 7 / 2) log(\"\" + 7 / 2.0) log(\"\" + 7 % 3) }")));
        test("string concatenation converts int/float/bool", () ->
            eq(List.of("a1 2.5 true"), runTick(HDR + "on tick(n) { log(\"a\" + 1 + \" \" + 2.5 + \" \" + true) }")));
        test("string equality uses value comparison", () ->
            eq(List.of("same", "diff"), runTick(HDR + "on tick(n) { let a = \"x\" + \"y\" if a == \"xy\" { log(\"same\") } if a != \"xy\" { log(\"bad\") } else { log(\"diff\") } }")));
        test("while loop + var + recursion (fib 10 = 55)", () ->
            eq(List.of("10", "55"), runTick(HDR + "fn fib(k: int) -> int { if k < 2 { return k } return fib(k - 1) + fib(k - 2) }\n" +
                "on tick(n) { var i = 0 while i < 10 { i = i + 1 } log(\"\" + i) log(\"\" + fib(10)) }")));
        test("while(true) with return compiles (no javac unreachable errors)", () ->
            eq(List.of("ok"), runTick(HDR + "fn f() -> int { var i = 0 while true { i = i + 1 if i > 3 { return i } } return 0 }\non tick(n) { if f() == 4 { log(\"ok\") } }")));
        test("else-if chain", () ->
            eq(List.of("mid"), runTick(HDR + "fn d(n: int) -> string { if n < 10 { return \"early\" } else if n < 50 { return \"mid\" } else { return \"late\" } }\non tick(n) { log(d(20)) }")));
        test("unicode and escapes survive code generation", () ->
            eq(List.of("Perché \"ok\"\n\\"), runTick(HDR + "on tick(n) { log(\"Perché \\\"ok\\\"\\n\\\\\") }")));
        test("player events and methods", () -> {
            NovaProgram p = load(HDR + "on player_join(player) { player.send_message(\"Hi \" + player.name) player.heal(5) }");
            FakePlayer fp = new FakePlayer();
            p.dispatch("player_join", new Object[]{fp});
            eq(List.of("Hi Steve"), fp.chat); eq(15.0, fp.health);
        });
        test("command runs; unknown command returns false", () -> {
            NovaProgram p = load(HDR + "command \"heal\" { description = \"d\" execute(player) { player.heal(20) player.send_message(\"ok\") } }");
            FakePlayer fp = new FakePlayer();
            yes(p.runCommand("heal", fp), "ran"); eq(30.0, fp.health); eq(List.of("ok"), fp.chat);
            yes(!p.runCommand("nope", fp), "unknown");
            eq(Set.of("heal"), p.commands());
        });
        test("events() and declarations() expose what the program defines", () -> {
            NovaProgram p = load(HDR + "item ruby { name = \"Ruby\" stack_size = 16 rarity = rare }\non tick(n) { }");
            eq(Set.of("tick"), p.events());
            yes(p.declarations().contains("item:ruby name=\"Ruby\" rarity=rare stack_size=16"), "declarations: " + p.declarations());
        });
        test("structuralSignature ignores function bodies but not items/mod metadata", () -> {
            String a = load(HDR + "item r { name = \"R\" } fn f() -> int { return 1 }").structuralSignature();
            String b = load(HDR + "item r { name = \"R\" } fn f() -> int { return 2 }").structuralSignature();
            String c = load(HDR + "item r { name = \"R2\" } fn f() -> int { return 1 }").structuralSignature();
            eq(a, b); yes(!a.equals(c), "item change must change signature");
        });
        test("uncaught runtime errors (division by zero) surface to the host as exceptions", () ->
            throwsEx(Exception.class, () -> load(HDR + "on tick(n) { log(\"\" + (1 / (n - 1))) }").dispatch("tick", new Object[]{1})));

        System.out.println("== Examples ==");
        Path ex = root.resolve("examples");
        if (Files.isDirectory(ex)) {
            List<Path> mains;
            try (Stream<Path> s = Files.walk(ex)) { mains = s.filter(p -> p.getFileName().toString().equals("main.nova")).sorted().collect(Collectors.toList()); }
            yes(mains.size() >= 9, "expected the example projects, found " + mains.size());
            for (Path m : mains) test("example compiles: " + ex.relativize(m), () -> {
                NovaCompiler.Result r = NovaCompiler.compile(m.toString(), Files.readString(m));
                yes(r.ok(), "\n" + r.renderDiagnostics());
                yes(!r.classes().isEmpty(), "class files produced");
                Loaders.instantiate(r.classes()); // JVM verification passes
            });
        } else System.out.println("  (examples dir not found at " + ex + ")");

        System.exit(T.summary("compiler"));
    }
}
