package dev.nova.compiler;

import dev.nova.compiler.Ast.*;
import java.util.*;

/** Recursive-descent parser. Syntax errors are reported (never ignored); recovery resumes at the next top-level declaration. */
public final class Parser {
    private static final class ParseError extends RuntimeException {
        final Diagnostic d;
        ParseError(Diagnostic d) { super(d.message(), null, false, false); this.d = d; }
    }
    private static final Set<String> TOP = Set.of("mod", "fn", "on", "command", "item", "block", "creative_tab", "recipe", "entity", "block_entity", "loot_table", "tag", "fluid", "particle", "sound", "dimension", "biome", "effect", "enchantment", "import", "module");

    private final String file;
    private final List<Token> toks;
    private final List<Diagnostic> diags;
    private int p = 0;

    public Parser(String file, List<Token> tokens, List<Diagnostic> diags) { this.file = file; this.toks = tokens; this.diags = diags; }

    public Program parse() {
        List<Decl> decls = new ArrayList<>();
        while (cur().kind() != TokenKind.EOF) {
            int before = p;
            try { decls.add(decl()); }
            catch (ParseError e) { diags.add(e.d); sync(before); }
        }
        return new Program(file, decls);
    }

    // ---------- declarations ----------
    private Decl decl() {
        Token t = cur();
        if (t.kind() == TokenKind.KEYWORD) {
            switch (t.text()) {
                case "mod": return modDecl();
                case "fn": return fnDecl();
                case "on": return eventDecl();
                case "command": return commandDecl();
                case "import": return importDecl();
                case "module": return moduleDecl();
                case "item": case "block": case "creative_tab": case "recipe": case "entity": case "block_entity": case "loot_table": case "tag": case "fluid": case "particle": case "sound": case "dimension": case "biome": case "effect": case "enchantment": return objectDecl();
                case "for":
                    throw err("NOVA1020", "'" + t.text() + "' is not supported in Nova 0.1", "imports belong at the top level, see docs/developers/LANGUAGE.md", t);
                default: break;
            }
        }
        throw err("NOVA1010", "expected a declaration (mod, fn, on, command, item, block, creative_tab, recipe, entity, block_entity, loot_table, tag, fluid, particle, sound, dimension, biome, effect, enchantment, import, module) but found '" + show(t) + "'",
                "top-level code must be inside a declaration", t);
    }

    private ImportDecl importDecl() {
        Token k = next();
        // import module_name [as alias] [ { name1, name2 } ]
        Token modName = expectKind(TokenKind.IDENT, "NOVA1012", "a module name");
        String module = modName.value();
        List<String> names = new ArrayList<>();
        if (acceptSym("{")) {
            if (!cur().is("}")) {
                do {
                    Token n = expectKind(TokenKind.IDENT, "NOVA1012", "a name to import");
                    names.add(n.value());
                } while (acceptSym(","));
            }
            expectSym("}");
        }
        return new ImportDecl(pos(k, modName), module, names);
    }

    private ModuleDecl moduleDecl() {
        Token k = next();
        Token name = expectKind(TokenKind.IDENT, "NOVA1012", "a module name");
        expectSym("{");
        List<String> exports = new ArrayList<>();
        List<String> opens = new ArrayList<>();
        while (!cur().is("}")) {
            if (cur().kind() == TokenKind.EOF) throw err("NOVA1015", "unexpected end of file inside module block", "add a closing '}'", cur());
            Token kw = cur();
            if (kw.text().equals("export")) {
                next();
                Token exp = expectKind(TokenKind.IDENT, "NOVA1012", "an exported package/module");
                exports.add(exp.value());
            } else if (kw.text().equals("open")) {
                next();
                Token op = expectKind(TokenKind.IDENT, "NOVA1012", "an opened package/module");
                opens.add(op.value());
            } else {
                throw err("NOVA1011", "expected 'export' or 'open' in module block", "write: export my_package", kw);
            }
        }
        expectSym("}");
        return new ModuleDecl(pos(k, name), name.value(), exports, opens);
    }

    private ModDecl modDecl() {
        Token k = next();
        Token id = expectKind(TokenKind.STRING, "NOVA1011", "a string with the mod id, e.g. mod \"my_mod\" { ... }");
        List<Property> props = propertyBlock();
        return new ModDecl(pos(k, id), id.value(), props);
    }

    private FnDecl fnDecl() {
        Token k = next();
        Token name = expectKind(TokenKind.IDENT, "NOVA1012", "a function name");
        expectSym("(");
        List<Param> params = new ArrayList<>();
        if (!cur().is(")")) {
            do {
                Token pn = expectKind(TokenKind.IDENT, "NOVA1012", "a parameter name");
                expectSym(":");
                Type pt = typeName();
                params.add(new Param(pos(pn), pn.value(), pt));
            } while (acceptSym(","));
        }
        expectSym(")");
        Type ret = Type.VOID;
        if (acceptSym("->")) ret = typeName();
        Block body = block();
        return new FnDecl(pos(k, name), name.value(), params, ret, body);
    }

    private EventDecl eventDecl() {
        Token k = next();
        Token name = expectKind(TokenKind.IDENT, "NOVA1013", "an event name, e.g. on player_join(player) { ... }");
        List<Param> params = untypedParams();
        Block body = block();
        return new EventDecl(pos(k, name), name.value(), params, body);
    }

    private CommandDecl commandDecl() {
        Token k = next();
        Token name = expectKind(TokenKind.STRING, "NOVA1014", "a string with the command name, e.g. command \"heal\" { ... }");
        expectSym("{");
        List<Property> props = new ArrayList<>();
        List<Param> params = null;
        Block body = null;
        while (!cur().is("}")) {
            if (cur().kind() == TokenKind.EOF) throw err("NOVA1015", "unexpected end of file inside command block", "add a closing '}'", cur());
            if (cur().kind() == TokenKind.IDENT && cur().text().equals("execute") && peekTok(1).is("(")) {
                Token ex = next();
                if (body != null) throw err("NOVA1016", "command has more than one execute block", "keep a single execute(...) { ... }", ex);
                params = untypedParams();
                body = block();
            } else props.add(property());
        }
        expectSym("}");
        return new CommandDecl(pos(k, name), name.value(), props, params, body);
    }

    private ObjectDecl objectDecl() {
        Token k = next();
        Token id = expectKind(TokenKind.IDENT, "NOVA1017", "an identifier for the " + k.text() + " id, e.g. " + k.text() + " ruby { ... }");
        return new ObjectDecl(pos(k, id), k.text(), id.value(), propertyBlock());
    }

    private List<Property> propertyBlock() {
        expectSym("{");
        List<Property> props = new ArrayList<>();
        while (!cur().is("}")) {
            if (cur().kind() == TokenKind.EOF) throw err("NOVA1015", "unexpected end of file inside block", "add a closing '}'", cur());
            props.add(property());
        }
        expectSym("}");
        return props;
    }

    private Property property() {
        Token key = cur();
        if (key.kind() != TokenKind.IDENT && key.kind() != TokenKind.KEYWORD) {
            throw err("NOVA1018", "expected a property name, e.g. name = \"Ruby\"", "property names must be identifiers", key);
        }
        next();
        expectSym("=");
        Expr v = expr();
        acceptSym(";");
        return new Property(pos(key), key.value(), v);
    }

    private List<Param> untypedParams() {
        expectSym("(");
        List<Param> params = new ArrayList<>();
        if (!cur().is(")")) {
            do {
                Token pn = expectKind(TokenKind.IDENT, "NOVA1012", "a parameter name");
                params.add(new Param(pos(pn), pn.value(), Type.ERROR));
            } while (acceptSym(","));
        }
        expectSym(")");
        return params;
    }

    private Type typeName() {
        Token t = cur();
        if (t.kind() != TokenKind.IDENT && t.kind() != TokenKind.KEYWORD) throw err("NOVA1019", "expected a type name but found '" + show(t) + "'", "types: int, float, string, bool, Player, List, Map, Set", t);
        String name = t.text();
        next();
        Type base = Type.byName(name);
        if (base == null) throw err("NOVA1019", "unknown type '" + name + "'", "types: int, float, string, bool, Player, List, Map, Set", t);

        // Check for generic type parameters: List<int>, Map<string, int>, etc.
        if (acceptSym("<")) {
            List<Type> typeArgs = new ArrayList<>();
            if (!cur().is(">")) {
                do {
                    typeArgs.add(typeName());
                } while (acceptSym(","));
            }
            expectSym(">");
            // For now, we just return the base type but track the type arguments
            // In a full implementation, we'd create parameterized types
        }
        return base;
    }

    // ---------- statements ----------
    private Block block() {
        Token open = expectSym("{");
        List<Stmt> stmts = new ArrayList<>();
        while (!cur().is("}")) {
            if (cur().kind() == TokenKind.EOF) throw err("NOVA1015", "unexpected end of file: block opened here is never closed", "add a closing '}'", open);
            stmts.add(stmt());
            while (acceptSym(";")) { /* optional separators */ }
        }
        expectSym("}");
        return new Block(pos(open), stmts);
    }

    private Stmt stmt() {
        Token t = cur();
        if (t.is("let") || t.is("var")) {
            next();
            Token n = expectKind(TokenKind.IDENT, "NOVA1030", "a variable name");
            Type declared = null;
            if (acceptSym(":")) declared = typeName();
            expectSym("=");
            return new Let(pos(n), t.text().equals("var"), n.value(), declared, expr());
        }
        if (t.is("if")) return ifStmt();
        if (t.is("while")) { next(); Expr c = expr(); return new While(pos(t), c, block()); }
        if (t.is("for")) return forStmt();
        if (t.is("return")) {
            next();
            if (cur().is("}") || cur().is(";")) return new Return(pos(t), null);
            return new Return(pos(t), expr());
        }
        if (t.kind() == TokenKind.KEYWORD && (t.text().equals("import") || t.text().equals("for")))
            throw err("NOVA1020", "'" + t.text() + "' is not supported in Nova 0.1", "this feature is planned; see wiki/Nova-Language/Overview.md", t);
        if (t.kind() == TokenKind.IDENT && peekTok(1).is("=")) {
            next(); next();
            return new Assign(pos(t), t.value(), expr());
        }
        Expr e = expr();
        if (!(e instanceof Call) && !(e instanceof MethodCall))
            throw new ParseError(Diagnostic.error("NOVA1031", "this expression has no effect as a statement",
                    "only calls can be used as statements", file, e.pos.line(), e.pos.col(), Math.max(1, e.pos.length())));
        return new ExprStmt(pos(t), e);
    }

    private Stmt ifStmt() {
        Token k = next();
        Expr c = expr();
        Block then = block();
        Stmt other = null;
        if (cur().is("else")) {
            next();
            other = cur().is("if") ? ifStmt() : block();
        }
        return new If(pos(k), c, then, other);
    }

    private Stmt forStmt() {
        Token k = next();
        expectSym("(");
        // Expect: var <name> in <expr>
        Token varTok = expectKind(TokenKind.KEYWORD, "NOVA1050", "'var' in for loop");
        if (!varTok.text().equals("var")) throw err("NOVA1050", "expected 'var' in for loop but found '" + varTok.text() + "'", "write: for (var item in items) { ... }", varTok);
        Token name = expectKind(TokenKind.IDENT, "NOVA1051", "a loop variable name");
        expectSym("in");
        Expr iterable = expr();
        expectSym(")");
        Block body = block();
        return new For(pos(k), name.value(), iterable, body);
    }

    // ---------- expressions (precedence low -> high) ----------
    private Expr expr() { return or(); }

    private Expr or() { Expr l = and(); while (cur().is("||")) { Token o = next(); l = new Binary(pos(o), "||", l, and()); } return l; }
    private Expr and() { Expr l = equality(); while (cur().is("&&")) { Token o = next(); l = new Binary(pos(o), "&&", l, equality()); } return l; }
    private Expr equality() {
        Expr l = relational();
        while (cur().is("==") || cur().is("!=")) { Token o = next(); l = new Binary(pos(o), o.text(), l, relational()); }
        return l;
    }
    private Expr relational() {
        Expr l = additive();
        while (cur().is("<") || cur().is("<=") || cur().is(">") || cur().is(">=")) { Token o = next(); l = new Binary(pos(o), o.text(), l, additive()); }
        return l;
    }
    private Expr additive() {
        Expr l = multiplicative();
        while (cur().is("+") || cur().is("-")) { Token o = next(); l = new Binary(pos(o), o.text(), l, multiplicative()); }
        return l;
    }
    private Expr multiplicative() {
        Expr l = unary();
        while (cur().is("*") || cur().is("/") || cur().is("%")) { Token o = next(); l = new Binary(pos(o), o.text(), l, unary()); }
        return l;
    }
    private Expr unary() {
        if (cur().is("!") || cur().is("-")) { Token o = next(); return new Unary(pos(o), o.text(), unary()); }
        return postfix();
    }
    private Expr postfix() {
        Expr e = primary();
        while (cur().is(".")) {
            next();
            Token n = expectKind(TokenKind.IDENT, "NOVA1032", "a member name after '.'");
            if (cur().is("(")) e = new MethodCall(pos(n), e, n.value(), args());
            else e = new Member(pos(n), e, n.value());
        }
        return e;
    }
    private List<Expr> args() {
        expectSym("(");
        List<Expr> a = new ArrayList<>();
        if (!cur().is(")")) do { a.add(expr()); } while (acceptSym(","));
        expectSym(")");
        return a;
    }
    private Expr primary() {
        Token t = cur();
        switch (t.kind()) {
            case INT: {
                next();
                long v;
                try { v = Long.parseLong(t.text()); } catch (NumberFormatException e) { v = Long.MAX_VALUE; }
                if (v > Integer.MAX_VALUE) throw err("NOVA1033", "integer literal '" + t.text() + "' is out of range for int", "int is 32-bit (max 2147483647); use a float for larger values", t);
                return new IntLit(pos(t), v);
            }
            case FLOAT: next(); return new FloatLit(pos(t), t.text());
            case STRING: next(); return new StrLit(pos(t), t.value());
            case IDENT:
                next();
                if (cur().is("(")) return new Call(pos(t), t.value(), args());
                return new Ident(pos(t), t.value());
            case KEYWORD:
                if (t.text().equals("true") || t.text().equals("false")) { next(); return new BoolLit(pos(t), t.text().equals("true")); }
                break;
            case SYMBOL:
                if (t.text().equals("(")) { next(); Expr e = expr(); expectSym(")"); return e; }
                break;
            default: break;
        }
        throw err("NOVA1034", "expected an expression but found '" + show(t) + "'", "a value, variable, call or parenthesized expression", t);
    }

    // ---------- helpers ----------
    private Token cur() { return toks.get(p); }
    private Token peekTok(int n) { return toks.get(Math.min(p + n, toks.size() - 1)); }
    private Token next() { Token t = toks.get(p); if (t.kind() != TokenKind.EOF) p++; return t; }
    private boolean acceptSym(String s) { if (cur().is(s)) { next(); return true; } return false; }
    private Token expectSym(String s) {
        if (!cur().is(s)) throw err("NOVA1040", "expected '" + s + "' but found '" + show(cur()) + "'", "insert '" + s + "'", cur());
        return next();
    }
    private Token expectKind(TokenKind k, String code, String what) {
        if (cur().kind() != k) throw err(code, "expected " + what + " but found '" + show(cur()) + "'", null, cur());
        return next();
    }
    private static String show(Token t) { return t.kind() == TokenKind.EOF ? "end of file" : t.text(); }
    private Pos pos(Token t) { return new Pos(t.line(), t.col(), Math.max(1, t.length())); }
    private Pos pos(Token a, Token b) { return new Pos(a.line(), a.col(), a.line() == b.line() ? b.col() + b.length() - a.col() : a.length()); }
    private ParseError err(String code, String msg, String hint, Token t) {
        return new ParseError(Diagnostic.error(code, msg, hint, file, t.line(), t.col(), Math.max(1, t.length())));
    }
    private void sync(int startedAt) {
        if (p == startedAt) next(); // guarantee progress
        int depth = 0;
        while (cur().kind() != TokenKind.EOF) {
            Token t = cur();
            if (t.is("{")) depth++;
            else if (t.is("}")) { if (depth > 0) depth--; }
            else if (depth == 0 && t.kind() == TokenKind.KEYWORD && TOP.contains(t.text())) return;
            next();
        }
    }
}
