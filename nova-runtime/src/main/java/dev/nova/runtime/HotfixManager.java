package dev.nova.runtime;

import dev.nova.protocol.PatchRequest;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.HexFormat;

/**
 * Hotfix Manager - handles background download, verification, and application of live bug fixes.
 *
 * Version convention:
 * - 1.0.0 = release
 * - 1.0.1 = update (content/feature)
 * - 1.0.1-hotfix = live fix candidate (logic only, no structural changes)
 * - 1.1.0 = structural change (requires restart)
 */
public final class HotfixManager implements AutoCloseable {
    private final String modId;
    private final Path cacheDir;
    private final Consumer<String> logger;
    private final ExecutorService downloadExecutor;
    private final ScheduledExecutorService scheduler;
    private final Map<String, HotfixPatch> availablePatches = new ConcurrentHashMap<>();
    private final Map<String, HotfixPatch> appliedPatches = new ConcurrentHashMap<>();
    private volatile boolean running = false;
    private String currentVersion;

    public HotfixManager(String modId, Path cacheDir, String currentVersion, Consumer<String> logger) {
        this.modId = modId;
        this.cacheDir = cacheDir;
        this.currentVersion = currentVersion;
        this.logger = logger;
        this.downloadExecutor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "hotfix-download");
            t.setDaemon(true);
            return t;
        });
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "hotfix-scheduler");
            t.setDaemon(true);
            return t;
        });
        try { Files.createDirectories(cacheDir); } catch (IOException e) { log("Failed to create cache dir: " + e); }
    }

    private void log(String msg) {
        if (logger != null) logger.accept("[HotfixManager] " + msg);
        else System.out.println("[HotfixManager] " + msg);
    }

    /**
     * Start the hotfix manager - begins periodic checking for updates.
     */
    public void start(int checkIntervalMinutes) {
        if (running) return;
        running = true;
        // Check immediately
        checkForUpdates();
        // Then schedule periodic checks
        scheduler.scheduleAtFixedRate(this::checkForUpdates, checkIntervalMinutes, checkIntervalMinutes, TimeUnit.MINUTES);
        log("Started hotfix manager for " + modId + " (check interval: " + checkIntervalMinutes + " min)");
    }

    /**
     * Stop the hotfix manager.
     */
    public void stop() {
        running = false;
        scheduler.shutdownNow();
        downloadExecutor.shutdownNow();
        log("Stopped hotfix manager for " + modId);
    }

    @Override
    public void close() {
        stop();
    }

    /**
     * Check for available hotfixes from the server.
     */
    public void checkForUpdates() {
        if (!running) return;
        downloadExecutor.submit(() -> {
            try {
                List<HotfixPatch> patches = fetchPatchManifest();
                for (HotfixPatch patch : patches) {
                    if (shouldApplyPatch(patch)) {
                        availablePatches.put(patch.version(), patch);
                        log("Found hotfix: " + patch.version() + " - " + patch.description());
                    }
                }
            } catch (Exception e) {
                log("Failed to check for updates: " + e);
            }
        });
    }

    /**
     * Manually trigger a check for updates.
     */
    public CompletableFuture<Void> checkForUpdatesAsync() {
        CompletableFuture<Void> future = new CompletableFuture<>();
        downloadExecutor.submit(() -> {
            try {
                checkForUpdates();
                future.complete(null);
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    /**
     * Download and apply a specific hotfix.
     */
    public CompletableFuture<HotfixResult> applyHotfix(String version) {
        CompletableFuture<HotfixResult> future = new CompletableFuture<>();
        downloadExecutor.submit(() -> {
            try {
                HotfixPatch patch = availablePatches.get(version);
                if (patch == null) {
                    // Try to fetch it
                    patch = fetchPatch(version);
                    if (patch == null) {
                        future.complete(new HotfixResult(false, "Hotfix not found: " + version));
                        return;
                    }
                }

                // Verify the patch
                if (!verifyPatch(patch)) {
                    future.complete(new HotfixResult(false, "Patch verification failed: " + version));
                    return;
                }

                // Apply the patch (this would integrate with ProgramHost)
                boolean applied = applyPatch(patch);
                if (applied) {
                    appliedPatches.put(version, patch);
                    currentVersion = version; // Update current version to hotfix version
                    availablePatches.remove(version);
                    future.complete(new HotfixResult(true, "Applied hotfix: " + version));
                } else {
                    future.complete(new HotfixResult(false, "Failed to apply hotfix: " + version));
                }
            } catch (Exception e) {
                log("Error applying hotfix " + version + ": " + e);
                future.complete(new HotfixResult(false, "Error: " + e.getMessage()));
            }
        });
        return future;
    }

    /**
     * Rollback a hotfix (revert to previous version).
     */
    public CompletableFuture<HotfixResult> rollbackHotfix(String version) {
        CompletableFuture<HotfixResult> future = new CompletableFuture<>();
        downloadExecutor.submit(() -> {
            try {
                HotfixPatch patch = appliedPatches.get(version);
                if (patch == null) {
                    future.complete(new HotfixResult(false, "Hotfix not applied: " + version));
                    return;
                }

                // Rollback by reverting to the previous version
                // In a real implementation, this would swap back to the previous classes
                boolean rolledBack = rollbackPatch(patch);
                if (rolledBack) {
                    appliedPatches.remove(version);
                    // Find the previous version (could be base version or another hotfix)
                    String prevVersion = findPreviousVersion(version);
                    currentVersion = prevVersion;
                    future.complete(new HotfixResult(true, "Rolled back hotfix: " + version + " -> " + prevVersion));
                } else {
                    future.complete(new HotfixResult(false, "Failed to rollback hotfix: " + version));
                }
            } catch (Exception e) {
                log("Error rolling back hotfix " + version + ": " + e);
                future.complete(new HotfixResult(false, "Error: " + e.getMessage()));
            }
        });
        return future;
    }

    /**
     * Get all available (not yet applied) hotfixes.
     */
    public List<HotfixPatch> getAvailableHotfixes() {
        return new ArrayList<>(availablePatches.values());
    }

    /**
     * Get all applied hotfixes.
     */
    public List<HotfixPatch> getAppliedHotfixes() {
        return new ArrayList<>(appliedPatches.values());
    }

    /**
     * Get current version (including any applied hotfixes).
     */
    public String getCurrentVersion() {
        return currentVersion;
    }

    /**
     * Set the current base version (called when mod is updated/restarted).
     */
    public void setCurrentVersion(String version) {
        this.currentVersion = version;
    }

    /**
     * Fetch the patch manifest from the server.
     * Returns a list of available hotfix patches.
     */
    private List<HotfixPatch> fetchPatchManifest() throws IOException {
        // In a real implementation, this would download from a configured server
        // For now, return empty list
        log("Fetching patch manifest from server...");
        return List.of();
    }

    /**
     * Fetch a specific patch from the server.
     */
    private HotfixPatch fetchPatch(String version) throws IOException {
        log("Fetching patch " + version + " from server...");
        // In a real implementation, download the patch file
        return null;
    }

    /**
     * Determine if a patch should be applied.
     * Checks version compatibility, hotfix vs structural, etc.
     */
    private boolean shouldApplyPatch(HotfixPatch patch) {
        // Only apply hotfixes (not structural updates)
        if (!patch.isHotfix()) {
            log("Skipping non-hotfix patch: " + patch.version());
            return false;
        }

        // Check if already applied
        if (appliedPatches.containsKey(patch.version())) {
            return false;
        }

        // Check if compatible with current version
        if (!isVersionCompatible(patch.baseVersion(), currentVersion)) {
            log("Patch " + patch.version() + " not compatible with current version " + currentVersion);
            return false;
        }

        // Check if newer than any applied hotfix
        for (String appliedVersion : appliedPatches.keySet()) {
            if (compareVersions(appliedVersion, patch.version()) >= 0) {
                return false;
            }
        }

        return true;
    }

    /**
     * Verify a patch's integrity and authenticity.
     */
    private boolean verifyPatch(HotfixPatch patch) {
        try {
            // Verify SHA-256 checksum
            if (patch.checksum() != null && !patch.checksum().isEmpty()) {
                String computed = computeChecksum(patch.classes());
                if (!computed.equalsIgnoreCase(patch.checksum())) {
                    log("Checksum mismatch for patch " + patch.version());
                    return false;
                }
            }

            // Verify digital signature (if provided)
            if (patch.signature() != null && !patch.signature().isEmpty()) {
                if (!verifySignature(patch)) {
                    log("Signature verification failed for patch " + patch.version());
                    return false;
                }
            }

            // Verify structural signature matches (for hotfixes, must match base)
            if (!patch.structuralSignature().equals(patch.baseStructuralSignature())) {
                log("Structural signature mismatch - hotfix contains structural changes: " + patch.version());
                return false;
            }

            return true;
        } catch (Exception e) {
            log("Patch verification error: " + e);
            return false;
        }
    }

    /**
     * Apply a patch to the running mod.
     * This integrates with the ProgramHost's live patching system.
     */
    private boolean applyPatch(HotfixPatch patch) {
        log("Applying hotfix: " + patch.version());
        // In a real implementation, this would:
        // 1. Create a PatchRequest from the patch classes
        // 2. Submit it to the ProgramHost
        // 3. Wait for the result
        return true; // Placeholder
    }

    /**
     * Rollback a patch.
     */
    private boolean rollbackPatch(HotfixPatch patch) {
        log("Rolling back hotfix: " + patch.version());
        // In a real implementation, this would revert to the previous classes
        return true; // Placeholder
    }

    /**
     * Find the previous version before a given hotfix.
     */
    private String findPreviousVersion(String version) {
        // Find the latest applied hotfix that's older than this one
        String prev = currentVersion;
        for (String applied : appliedPatches.keySet()) {
            if (!applied.equals(version) && compareVersions(applied, version) < 0) {
                if (compareVersions(applied, prev) > 0) {
                    prev = applied;
                }
            }
        }
        return prev;
    }

    /**
     * Compute SHA-256 checksum of patch classes.
     */
    private String computeChecksum(Map<String, byte[]> classes) throws NoSuchAlgorithmException {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        // Sort classes by name for deterministic checksum
        List<String> sortedNames = classes.keySet().stream().sorted().toList();
        for (String name : sortedNames) {
            md.update(name.getBytes(StandardCharsets.UTF_8));
            md.update(classes.get(name));
        }
        return HexFormat.of().formatHex(md.digest());
    }

    /**
     * Verify the digital signature of a patch.
     */
    private boolean verifySignature(HotfixPatch patch) {
        // In a real implementation, verify against a known public key
        return true; // Placeholder
    }

    /**
     * Check if a patch's base version is compatible with the current version.
     * For hotfixes, the base version must match exactly or be a compatible update.
     */
    private boolean isVersionCompatible(String baseVersion, String currentVersion) {
        // For hotfixes, base version must match the release/update version
        // e.g., hotfix 1.0.1-hotfix.1 is compatible with base 1.0.1
        String baseNormalized = normalizeVersion(baseVersion);
        String currentNormalized = normalizeVersion(currentVersion);
        return baseNormalized.equals(currentNormalized) ||
               isHotfixOf(currentVersion, baseVersion);
    }

    /**
     * Normalize version by removing hotfix suffix.
     */
    private String normalizeVersion(String version) {
        int hotfixIndex = version.indexOf("-hotfix");
        return hotfixIndex >= 0 ? version.substring(0, hotfixIndex) : version;
    }

    /**
     * Check if a version is a hotfix of a base version.
     */
    private boolean isHotfixOf(String version, String baseVersion) {
        String baseNormalized = normalizeVersion(baseVersion);
        String versionNormalized = normalizeVersion(version);
        return version.startsWith(baseNormalized + "-hotfix") && versionNormalized.equals(baseNormalized);
    }

    /**
     * Compare two versions (including hotfix suffixes).
     * Returns negative if v1 < v2, 0 if equal, positive if v1 > v2.
     */
    public static int compareVersions(String v1, String v2) {
        // Parse main version and hotfix parts
        String[] parts1 = parseVersion(v1);
        String[] parts2 = parseVersion(v2);

        // Compare main version (major.minor.patch)
        for (int i = 0; i < 3; i++) {
            int n1 = i < parts1.length ? Integer.parseInt(parts1[i]) : 0;
            int n2 = i < parts2.length ? Integer.parseInt(parts2[i]) : 0;
            if (n1 != n2) return Integer.compare(n1, n2);
        }

        // Compare hotfix parts
        boolean hotfix1 = parts1.length > 3;
        boolean hotfix2 = parts2.length > 3;

        if (hotfix1 && !hotfix2) return 1;  // hotfix > base
        if (!hotfix1 && hotfix2) return -1; // base < hotfix
        if (!hotfix1 && !hotfix2) return 0; // both base, equal

        // Both are hotfixes, compare hotfix number
        int hf1 = hotfix1 ? Integer.parseInt(parts1[3]) : 0;
        int hf2 = hotfix2 ? Integer.parseInt(parts2[3]) : 0;
        return Integer.compare(hf1, hf2);
    }

    private static String[] parseVersion(String version) {
        // Split by . and -hotfix.
        // e.g., "1.0.1-hotfix.2" -> ["1", "0", "1", "2"]
        String[] mainAndHotfix = version.split("-hotfix\\.", 2);
        String[] main = mainAndHotfix[0].split("\\.");
        if (mainAndHotfix.length == 2) {
            String[] result = new String[main.length + 1];
            System.arraycopy(main, 0, result, 0, main.length);
            result[main.length] = mainAndHotfix[1];
            return result;
        }
        return main;
    }

    /**
     * A hotfix patch with metadata.
     */
    public static final class HotfixPatch {
        private final String version;
        private final String baseVersion;
        private final String description;
        private final Instant timestamp;
        private final Map<String, byte[]> classes;
        private final String structuralSignature;
        private final String baseStructuralSignature;
        private final String checksum;
        private final String signature;

        public HotfixPatch(String version, String baseVersion, String description, Instant timestamp,
                           Map<String, byte[]> classes, String structuralSignature,
                           String baseStructuralSignature, String checksum, String signature) {
            this.version = version;
            this.baseVersion = baseVersion;
            this.description = description;
            this.timestamp = timestamp;
            this.classes = classes == null ? Map.of() : Map.copyOf(classes);
            this.structuralSignature = structuralSignature;
            this.baseStructuralSignature = baseStructuralSignature;
            this.checksum = checksum;
            this.signature = signature;
        }

        public String version() { return version; }
        public String baseVersion() { return baseVersion; }
        public String description() { return description; }
        public Instant timestamp() { return timestamp; }
        public Map<String, byte[]> classes() { return classes; }
        public String structuralSignature() { return structuralSignature; }
        public String baseStructuralSignature() { return baseStructuralSignature; }
        public String checksum() { return checksum; }
        public String signature() { return signature; }

        public boolean isHotfix() {
            return version.contains("-hotfix");
        }

        public static HotfixPatch fromPatchRequest(PatchRequest req, String baseVersion, String baseStructuralSignature,
                                                   String description, String checksum, String signature) {
            return new HotfixPatch(
                // Generate hotfix version: baseVersion-hotfix.N
                baseVersion + "-hotfix." + (System.currentTimeMillis() % 1000),
                baseVersion,
                description,
                Instant.now(),
                req.classes(),
                req.signature(),
                baseStructuralSignature,
                checksum,
                signature
            );
        }
    }

    /**
     * Result of a hotfix operation.
     */
    public static final class HotfixResult {
        private final boolean success;
        private final String message;

        public HotfixResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }

        public boolean success() { return success; }
        public String message() { return message; }
    }
}