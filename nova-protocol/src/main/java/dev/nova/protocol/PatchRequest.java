package dev.nova.protocol;

import java.util.Map;

/** A compiled update for one mod: JVM class files keyed by binary name. */
public record PatchRequest(long seq, String modId, String signature, Map<String, byte[]> classes) {}
