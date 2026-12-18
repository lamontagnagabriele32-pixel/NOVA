package dev.nova.runtime;

import dev.nova.api.Version;
import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * CurseForge API Client for Nova.
 * Supports the version convention:
 * - 1.0.0 = release
 * - 1.0.1 = update
 * - 1.0.1-hotfix = live fix candidate
 * - 1.1.0 = structural change (requires restart)
 */
public final class CurseForgeClient implements AutoCloseable {
    private static final String BASE_URL = "https://api.curseforge.com/v1";
    private final HttpClient httpClient;
    private final String apiKey;
    private final Consumer<String> logger;

    public CurseForgeClient(String apiKey, Consumer<String> logger) {
        this.apiKey = apiKey;
        this.logger = logger;
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30))
            .build();
    }

    private void log(String msg) {
        if (logger != null) logger.accept("[CurseForge] " + msg);
        else System.out.println("[CurseForge] " + msg);
    }

    /**
     * Search for mods on CurseForge.
     */
    public CompletableFuture<List<ModInfo>> searchMods(String query, int gameId, String categoryId, int pageSize) {
        return request("GET", "/mods/search", Map.of(
            "gameId", String.valueOf(gameId),
            "searchFilter", query,
            "categoryId", categoryId,
            "pageSize", String.valueOf(pageSize),
            "sortField", "2", // Popularity
            "sortOrder", "desc"
        ), ModSearchResponse.class).thenApply(r -> r != null ? r.data() : List.of());
    }

    /**
     * Get a mod by ID.
     */
    public CompletableFuture<Optional<ModInfo>> getMod(int modId) {
        return request("GET", "/mods/" + modId, Map.of(), ModResponse.class)
            .thenApply(r -> r != null ? Optional.of(r.data()) : Optional.empty());
    }

    /**
     * Get files for a mod.
     */
    public CompletableFuture<List<ModFile>> getModFiles(int modId, String gameVersion, String modLoaderType) {
        Map<String, String> params = new HashMap<>();
        params.put("gameVersion", gameVersion);
        if (modLoaderType != null) params.put("modLoaderType", modLoaderType);
        return request("GET", "/mods/" + modId + "/files", params, ModFilesResponse.class)
            .thenApply(r -> r != null ? r.data() : List.of());
    }

    /**
     * Get a specific file.
     */
    public CompletableFuture<Optional<ModFile>> getFile(int modId, int fileId) {
        return request("GET", "/mods/" + modId + "/files/" + fileId, Map.of(), ModFileResponse.class)
            .thenApply(r -> r != null ? Optional.of(r.data()) : Optional.empty());
    }

    /**
     * Download a mod file.
     */
    public CompletableFuture<Path> downloadFile(ModFile file, Path destinationDir) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Path dest = destinationDir.resolve(file.fileName());
                HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(file.downloadUrl()))
                    .timeout(Duration.ofMinutes(5))
                    .GET()
                    .build();
                HttpResponse<Path> response = httpClient.send(request, HttpResponse.BodyHandlers.ofFile(dest));
                if (response.statusCode() == 200) {
                    log("Downloaded: " + file.fileName() + " to " + dest);
                    return dest;
                } else {
                    throw new IOException("Download failed: " + response.statusCode());
                }
            } catch (Exception e) {
                log("Download failed for " + file.fileName() + ": " + e);
                throw new CompletionException(e);
            }
        });
    }

    /**
     * Get game versions for a game.
     */
    public CompletableFuture<List<GameVersion>> getGameVersions(int gameId) {
        return request("GET", "/games/" + gameId + "/versions", Map.of(), GameVersionsResponse.class)
            .thenApply(r -> r != null ? r.data() : List.of());
    }

    /**
     * Get categories for a game.
     */
    public CompletableFuture<List<Category>> getCategories(int gameId, String gameVersion) {
        Map<String, String> params = new HashMap<>();
        params.put("gameVersion", gameVersion);
        return request("GET", "/games/" + gameId + "/categories", params, CategoriesResponse.class)
            .thenApply(r -> r != null ? r.data() : List.of());
    }

    /**
     * Get Minecraft mod loader types.
     */
    public CompletableFuture<List<ModLoader>> getModLoaders(int gameId) {
        return request("GET", "/games/" + gameId + "/modloaders", Map.of(), ModLoadersResponse.class)
            .thenApply(r -> r != null ? r.data() : List.of());
    }

    /**
     * Upload a new mod file (for mod authors).
     */
    public CompletableFuture<Optional<ModFile>> uploadFile(int modId, Path filePath, FileMetadata metadata) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                // In a real implementation, this would use multipart/form-data
                // For now, return empty as it requires proper authentication and API endpoints
                log("Upload not fully implemented - would upload: " + filePath);
                return Optional.empty();
            } catch (Exception e) {
                log("Upload failed: " + e);
                throw new CompletionException(e);
            }
        });
    }

    /**
     * Parse a CurseForge version string into a Nova Version.
     * Handles the version convention:
     * - 1.0.0 = release
     * - 1.0.1 = update
     * - 1.0.1-hotfix = live fix candidate
     * - 1.1.0 = structural
     */
    public static Version parseVersion(String versionString) {
        if (versionString == null || versionString.isBlank()) {
            return new Version(0, 0, 0);
        }

        // Remove any prefixes like "v"
        String clean = versionString.trim().replaceFirst("^v", "");

        // Check for hotfix suffix
        int hotfixIndex = clean.indexOf("-hotfix");
        boolean isHotfix = hotfixIndex >= 0;
        String baseVersion = isHotfix ? clean.substring(0, hotfixIndex) : clean;

        String[] parts = baseVersion.split("\\.");
        int major = parts.length > 0 ? Integer.parseInt(parts[0]) : 0;
        int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
        int patch = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;

        Version version = new Version(major, minor, patch);

        // For hotfix versions, we could add metadata
        // Currently Version doesn't support hotfix suffix, but we can track it separately

        return version;
    }

    /**
     * Determine the release type from a version string.
     */
    public static ReleaseType getReleaseType(String versionString) {
        if (versionString == null || versionString.isBlank()) return ReleaseType.UNKNOWN;

        String clean = versionString.trim().replaceFirst("^v", "");

        if (clean.contains("-hotfix")) return ReleaseType.HOTFIX;

        String[] parts = clean.split("\\.");
        if (parts.length >= 3) {
            int patch = Integer.parseInt(parts[2]);
            if (patch == 0) {
                // Check if minor is also 0 (major release)
                int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
                if (minor == 0) return ReleaseType.MAJOR;
                return ReleaseType.MINOR;
            }
        }
        return ReleaseType.PATCH;
    }

    private <T> CompletableFuture<T> request(String method, String path, Map<String, String> params, Class<T> responseType) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                StringBuilder url = new StringBuilder(BASE_URL).append(path);
                if (!params.isEmpty()) {
                    url.append("?");
                    boolean first = true;
                    for (Map.Entry<String, String> e : params.entrySet()) {
                        if (!first) url.append("&");
                        url.append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8))
                           .append("=")
                           .append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
                        first = false;
                    }
                }

                HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url.toString()))
                    .timeout(Duration.ofSeconds(30))
                    .header("Accept", "application/json")
                    .header("x-api-key", apiKey);

                if ("POST".equals(method)) {
                    builder.POST(HttpRequest.BodyPublishers.noBody());
                } else {
                    builder.GET();
                }

                HttpRequest request = builder.build();
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

                if (response.statusCode() == 200) {
                    Gson gson = new Gson();
                    return gson.fromJson(response.body(), responseType);
                } else if (response.statusCode() == 404) {
                    return null;
                } else {
                    log("API error: " + response.statusCode() + " - " + response.body());
                    throw new IOException("API error: " + response.statusCode());
                }
            } catch (Exception e) {
                log("Request failed: " + e);
                throw new CompletionException(e);
            }
        });
    }

    @Override
    public void close() {
        // HttpClient doesn't need explicit closing in modern Java
    }

    // ==================== Data Classes ====================

    public enum ReleaseType { MAJOR, MINOR, PATCH, HOTFIX, UNKNOWN }

    public record ModSearchResponse(List<ModInfo> data) {}
    public record ModResponse(ModInfo data) {}
    public record ModFilesResponse(List<ModFile> data) {}
    public record ModFileResponse(ModFile data) {}
    public record GameVersionsResponse(List<GameVersion> data) {}
    public record CategoriesResponse(List<Category> data) {}
    public record ModLoadersResponse(List<ModLoader> data) {}

    public record ModInfo(
        int id,
        String name,
        String slug,
        String summary,
        String description,
        String websiteUrl,
        String logoUrl,
        int gameId,
        List<Integer> categories,
        List<Integer> classIds,
        String authors,
        int downloadCount,
        String dateCreated,
        String dateModified,
        String dateReleased,
        boolean isAvailable,
        List<ModFile> latestFiles,
        List<ModFile> latestFilesIndexes
    ) {}

    public record ModFile(
        int id,
        int modId,
        String fileName,
        String fileNameOnDisk,
        String displayName,
        String fileDescription,
        String downloadUrl,
        long fileSize,
        String gameVersion,
        String gameVersionTypeId,
        int modLoader,
        String hash,
        String hashAlgorithm,
        String fileDate,
        String releaseType,
        int fileStatus,
        List<FileDependency> dependencies,
        List<String> gameVersions
    ) {}

    public record FileDependency(
        int modId,
        String relationType
    ) {}

    public record GameVersion(
        String name,
        String gameVersionTypeId,
        String gameVersionId,
        String gameVersionDate,
        int sortOrder,
        int gameVersionType
    ) {}

    public record Category(
        int id,
        int gameId,
        String name,
        String slug,
        String url,
        String iconUrl,
        int classId,
        int classType
    ) {}

    public record ModLoader(
        int id,
        String name,
        String version
    ) {}

    public record FileMetadata(
        String changelog,
        String gameVersions,
        String releaseType, // "release", "beta", "alpha"
        List<Integer> dependencies // mod IDs
    ) {}
}