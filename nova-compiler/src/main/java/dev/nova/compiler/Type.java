package dev.nova.compiler;

public enum Type {
    INT("int", "int"), FLOAT("float", "double"), STRING("string", "String"), BOOL("bool", "boolean"),
    VOID("void", "void"), PLAYER("Player", "NovaPlayer"), ERROR("<error>", "Object"),
    // Collection types
    LIST("List", "java.util.List"), MAP("Map", "java.util.Map"), SET("Set", "java.util.Set"),
    ARRAY("Array", "Array"),
    // Event parameter types (use dot notation for Java source, $ only for bytecode)
    BLOCK_POS("BlockPos", "dev.nova.adapter.hooks.NovaHooks.BlockPos"),
    BLOCK_EVENT("BlockEvent", "dev.nova.adapter.hooks.NovaHooks.BlockEvent"),
    ENTITY_EVENT("EntityEvent", "dev.nova.adapter.hooks.NovaHooks.EntityEvent"),
    CHAT_EVENT("ChatEvent", "dev.nova.adapter.hooks.NovaHooks.ChatEvent"),
    SCREEN_EVENT("ScreenEvent", "dev.nova.adapter.hooks.NovaHooks.ScreenEvent");

    public final String nova, java;
    Type(String nova, String java) { this.nova = nova; this.java = java; }

    public boolean numeric() { return this == INT || this == FLOAT; }
    public boolean isCollection() { return this == LIST || this == MAP || this == SET; }
    /** value of this type can be assigned to a variable of type target (int widens to float). */
    public boolean assignableTo(Type target) {
        return this == ERROR || target == ERROR || this == target || (this == INT && target == FLOAT);
    }
    public static Type byName(String n) {
        for (Type t : values()) if (t != ERROR && t != VOID && t.nova.equals(n)) return t;
        return null;
    }
}
