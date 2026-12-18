package dev.nova.api;

/** Supported forms: "*", "1.2.3" (exact), ">=1.2.3", "^1.2.3" (compatible: same major; for 0.x same minor). */
public final class VersionRange {
    private final String text;
    private final Version low, highExclusive; // null = unbounded

    private VersionRange(String text, Version low, Version high) { this.text = text; this.low = low; this.highExclusive = high; }

    public static VersionRange parse(String s) {
        String t = s.trim();
        if (t.equals("*")) return new VersionRange(t, null, null);
        if (t.startsWith(">=")) return new VersionRange(t, Version.parse(t.substring(2)), null);
        if (t.startsWith("^")) {
            Version v = Version.parse(t.substring(1));
            Version hi = v.major() > 0 ? new Version(v.major() + 1, 0, 0) : new Version(0, v.minor() + 1, 0);
            return new VersionRange(t, v, hi);
        }
        Version v = Version.parse(t);
        return new VersionRange(t, v, new Version(v.major(), v.minor(), v.patch() + 1));
    }
    public boolean contains(Version v) {
        return (low == null || v.compareTo(low) >= 0) && (highExclusive == null || v.compareTo(highExclusive) < 0);
    }
    @Override public String toString() { return text; }
}