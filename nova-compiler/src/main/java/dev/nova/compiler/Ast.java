package dev.nova.compiler;

import java.util.List;

public final class Ast {
    private Ast() {}

    public record Pos(int line, int col, int length) {}
    public record Param(Pos pos, String name, Type type) {}
    public record Property(Pos pos, String key, Expr value) {}

    // ---------- expressions ----------
    public abstract static class Expr { public final Pos pos; public Type type = Type.ERROR; Expr(Pos p) { pos = p; } }
    public static final class IntLit extends Expr { public final long value; public IntLit(Pos p, long v) { super(p); value = v; } }
    public static final class FloatLit extends Expr { public final String text; public FloatLit(Pos p, String t) { super(p); text = t; } }
    public static final class StrLit extends Expr { public final String value; public StrLit(Pos p, String v) { super(p); value = v; } }
    public static final class BoolLit extends Expr { public final boolean value; public BoolLit(Pos p, boolean v) { super(p); value = v; } }
    /** Bare identifier: variable reference, or an enum-like constant in declaration properties (e.g. rarity = rare). */
    public static final class Ident extends Expr { public final String name; public Ident(Pos p, String n) { super(p); name = n; } }
    public static final class Binary extends Expr { public final String op; public final Expr left, right;
        public Binary(Pos p, String op, Expr l, Expr r) { super(p); this.op = op; left = l; right = r; } }
    public static final class Unary extends Expr { public final String op; public final Expr operand;
        public Unary(Pos p, String op, Expr e) { super(p); this.op = op; operand = e; } }
    public static final class Call extends Expr { public final String name; public final List<Expr> args;
        public Call(Pos p, String n, List<Expr> a) { super(p); name = n; args = a; } }
    public static final class MethodCall extends Expr { public final Expr target; public final String name; public final List<Expr> args;
        public String javaName;
        public MethodCall(Pos p, Expr t, String n, List<Expr> a) { super(p); target = t; name = n; args = a; } }
    public static final class Member extends Expr { public final Expr target; public final String name; public String javaName;
        public Member(Pos p, Expr t, String n) { super(p); target = t; name = n; } }

    // ---------- statements ----------
    public abstract static class Stmt { public final Pos pos; Stmt(Pos p) { pos = p; } }
    public static final class Block extends Stmt { public final List<Stmt> stmts; public Block(Pos p, List<Stmt> s) { super(p); stmts = s; } }
    public static final class Let extends Stmt { public final boolean mutable; public final String name; public final Type declared; public final Expr init; public Type type;
        public Let(Pos p, boolean m, String n, Type d, Expr i) { super(p); mutable = m; name = n; declared = d; init = i; } }
    public static final class Assign extends Stmt { public final String name; public final Expr value;
        public Assign(Pos p, String n, Expr v) { super(p); name = n; value = v; } }
    public static final class If extends Stmt { public final Expr cond; public final Block then; public final Stmt otherwise; // Block or If or null
        public If(Pos p, Expr c, Block t, Stmt o) { super(p); cond = c; then = t; otherwise = o; } }
    public static final class While extends Stmt { public final Expr cond; public final Block body;
        public While(Pos p, Expr c, Block b) { super(p); cond = c; body = b; } }
    public static final class For extends Stmt { public final String var; public final Expr iterable; public final Block body;
        public For(Pos p, String v, Expr it, Block b) { super(p); var = v; iterable = it; body = b; } }
    public static final class Return extends Stmt { public final Expr value; public Return(Pos p, Expr v) { super(p); value = v; } }
    public static final class ExprStmt extends Stmt { public final Expr expr; public ExprStmt(Pos p, Expr e) { super(p); expr = e; } }

    // ---------- declarations ----------
    public abstract static class Decl { public final Pos pos; Decl(Pos p) { pos = p; } }
    public static final class ModDecl extends Decl { public final String id; public final List<Property> props;
        public ModDecl(Pos p, String id, List<Property> props) { super(p); this.id = id; this.props = props; } }
    public static final class ImportDecl extends Decl { public final String module; public final List<String> names; // empty = import all
        public ImportDecl(Pos p, String m, List<String> n) { super(p); module = m; names = n; } }
    public static final class ModuleDecl extends Decl { public final String name; public final List<String> exports; public final List<String> opens;
        public ModuleDecl(Pos p, String n, List<String> e, List<String> o) { super(p); name = n; exports = e; opens = o; } }
    public static final class FnDecl extends Decl { public final String name; public final List<Param> params; public final Type returnType; public final Block body;
        public FnDecl(Pos p, String n, List<Param> ps, Type r, Block b) { super(p); name = n; params = ps; returnType = r; body = b; } }
    public static final class EventDecl extends Decl { public final String event; public final List<Param> params; public final Block body;
        public EventDecl(Pos p, String e, List<Param> ps, Block b) { super(p); event = e; params = ps; body = b; } }
    public static final class CommandDecl extends Decl { public final String name; public final List<Property> props; public final List<Param> params; public final Block body;
        public CommandDecl(Pos p, String n, List<Property> pr, List<Param> ps, Block b) { super(p); name = n; props = pr; params = ps; body = b; } }
    /** kind is "item", "block", "creative_tab", "recipe", "entity", "block_entity", "loot_table", "tag", "fluid", "particle", "sound", "dimension", "biome", "effect", "enchantment". */
    public static final class ObjectDecl extends Decl { public final String kind, id; public final List<Property> props;
        public ObjectDecl(Pos p, String k, String id, List<Property> pr) { super(p); kind = k; this.id = id; props = pr; } }

    public record Program(String file, List<Decl> decls) {}
}
