package dev.nova.api;

import java.util.function.BiConsumer;

/** Static facade used by generated code. The host installs a log sink. */
public final class Nova {
    private static volatile BiConsumer<String, String> sink =
            (mod, msg) -> System.out.println("[MOD " + mod + "] " + msg);

    private Nova() {}

    public static void setLogSink(BiConsumer<String, String> s) { sink = s == null ? (m, x) -> {} : s; }

    public static void log(String modId, String message) { sink.accept(modId, message); }

    /** Identity function: stops javac from constant-folding loop conditions (see Compiler wiki page). */
    public static boolean cond(boolean b) { return b; }
}
