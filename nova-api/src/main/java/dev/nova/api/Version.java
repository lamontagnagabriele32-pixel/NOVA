package dev.nova.api;

public record Version(int major, int minor, int patch) implements Comparable<Version> {
    public static Version parse(String s) {
        String[] p = s.trim().split("\\.", -1);
        if (p.length != 3) throw new IllegalArgumentException("not a MAJOR.MINOR.PATCH version: '" + s + "'");
        try { return new Version(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("not a MAJOR.MINOR.PATCH version: '" + s + "'"); }
    }
    @Override public int compareTo(Version o) {
        if (major != o.major) return Integer.compare(major, o.major);
        if (minor != o.minor) return Integer.compare(minor, o.minor);
        return Integer.compare(patch, o.patch);
    }
    @Override public String toString() { return major + "." + minor + "." + patch; }
}