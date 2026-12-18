package dev.nova.testkit;

import java.util.*;

/** Minimal dependency-free test runner (no network in the build environment => no JUnit). */
public final class T {
    private static int passed, failed;
    private static final List<String> failures = new ArrayList<>();

    public interface Body { void run() throws Exception; }

    public static void test(String name, Body b) {
        try { b.run(); passed++; System.out.println("  PASS  " + name); }
        catch (Throwable t) {
            failed++; failures.add(name);
            System.out.println("  FAIL  " + name + "\n        " + t);
            StackTraceElement[] st = t.getStackTrace();
            for (int i = 0; i < Math.min(4, st.length); i++) System.out.println("          at " + st[i]);
        }
    }
    /** Runs the body in a daemon thread; fails the test (and continues the suite) if it takes longer than {@code seconds}. */
    public static void testTimeout(String name, int seconds, Body b) {
        Throwable[] err = new Throwable[1];
        Thread t = new Thread(() -> { try { b.run(); } catch (Throwable x) { err[0] = x; } }, "test-" + name);
        t.setDaemon(true); t.start();
        try { t.join(seconds * 1000L); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        if (t.isAlive()) {
            t.interrupt();
            test(name, () -> { throw new AssertionError("TIMEOUT after " + seconds + " s (test body still running)"); });
        } else test(name, () -> { if (err[0] != null) { if (err[0] instanceof Exception) throw (Exception) err[0]; throw new AssertionError(err[0]); } });
    }
    public static void eq(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
    }
    public static void yes(boolean c, String msg) { if (!c) throw new AssertionError(msg); }
    public static void contains(String hay, String needle) {
        if (hay == null || !hay.contains(needle)) throw new AssertionError("expected to contain <" + needle + "> in <" + hay + ">");
    }
    public static <E extends Throwable> E throwsEx(Class<E> c, Body b) {
        try { b.run(); } catch (Throwable t) {
            if (c.isInstance(t)) return c.cast(t);
            throw new AssertionError("expected " + c.getSimpleName() + " but got " + t);
        }
        throw new AssertionError("expected " + c.getSimpleName() + " but nothing was thrown");
    }
    /** Prints the summary and returns the process exit code. */
    public static int summary(String suite) {
        System.out.println(suite + ": " + passed + " passed, " + failed + " failed");
        return failed == 0 ? 0 : 1;
    }
}
