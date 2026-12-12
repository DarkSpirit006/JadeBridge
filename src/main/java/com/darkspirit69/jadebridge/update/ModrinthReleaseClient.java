package com.darkspirit69.jadebridge.update;

import com.darkspirit69.jadebridge.JadeBridge;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;

/**
 * Queries Modrinth's {@code GET /project/jadebridge/version} endpoint for stable
 * releases compatible with an exact server Minecraft version and locally validates
 * every returned entry before considering it.
 */
public final class ModrinthReleaseClient {

    static final String DEFAULT_VERSIONS_URL = "https://api.modrinth.com/v2/project/jadebridge/version";
    private static final String VERSION_PAGE_PREFIX = "https://modrinth.com/project/jadebridge/version/";
    private static final Set<String> SUPPORTED_SERVER_LOADERS = Set.of("paper", "purpur", "folia");
    private static final Set<String> ALLOWED_DOWNLOAD_HOSTS = Set.of("cdn.modrinth.com", "cdn-raw.modrinth.com");
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    private final VersionComparator versionComparator;
    private final HttpClient httpClient;
    private final String versionsBaseUrl;
    private final String userAgent;
    private final Logger logger;

    public ModrinthReleaseClient(JadeBridge plugin, VersionComparator versionComparator) {
        this(
                versionComparator,
                HttpClient.newBuilder()
                        .connectTimeout(CONNECT_TIMEOUT)
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .build(),
                DEFAULT_VERSIONS_URL,
                "DarkSpirit006/JadeBridge/" + plugin.getPluginMeta().getVersion(),
                plugin.getSLF4JLogger());
    }

    ModrinthReleaseClient(
            VersionComparator versionComparator,
            HttpClient httpClient,
            String versionsBaseUrl,
            String userAgent,
            Logger logger) {
        this.versionComparator = Objects.requireNonNull(versionComparator, "versionComparator");
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
        this.versionsBaseUrl = Objects.requireNonNull(versionsBaseUrl, "versionsBaseUrl");
        this.userAgent = Objects.requireNonNull(userAgent, "userAgent");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public UpdateResult fetchLatestRelease(String minecraftVersion) {
        if (!versionComparator.isValidMinecraftVersion(minecraftVersion)) {
            return UpdateResult.unsupportedMinecraft(minecraftVersion);
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(buildVersionsUri(minecraftVersion))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Accept", "application/json")
                    .header("User-Agent", userAgent)
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                logger.warn("Modrinth update check returned HTTP {} for Minecraft {}", response.statusCode(), minecraftVersion);
                return UpdateResult.checkFailed(minecraftVersion);
            }
            JsonElement parsed = JsonParser.parseString(response.body());
            if (!parsed.isJsonArray()) {
                logger.warn("Modrinth returned a non-array update payload for Minecraft {}", minecraftVersion);
                return UpdateResult.checkFailed(minecraftVersion);
            }
            return parseVersions(parsed.getAsJsonArray(), minecraftVersion);
        } catch (IOException e) {
            logger.warn("Could not check Modrinth for JadeBridge updates: {}", e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.warn("Modrinth update check was interrupted");
        } catch (JsonParseException | IllegalArgumentException | IllegalStateException e) {
            logger.warn("Modrinth returned an unexpected update response: {}", e.getMessage());
        }
        return UpdateResult.checkFailed(minecraftVersion);
    }

    URI buildVersionsUri(String minecraftVersion) {
        JsonArray gameVersions = new JsonArray();
        gameVersions.add(minecraftVersion);
        String encodedGameVersions = URLEncoder.encode(gameVersions.toString(), StandardCharsets.UTF_8);
        String separator = versionsBaseUrl.contains("?") ? "&" : "?";
        return URI.create(versionsBaseUrl + separator + "game_versions=" + encodedGameVersions + "&include_changelog=false");
    }

    UpdateResult parseVersions(JsonArray versions, String minecraftVersion) {
        if (!versionComparator.isValidMinecraftVersion(minecraftVersion)) {
            return UpdateResult.unsupportedMinecraft(minecraftVersion);
        }

        List<String> compatibleReleases = new ArrayList<>();
        Set<String> seenVersions = new LinkedHashSet<>();
        Candidate latest = null;

        for (JsonElement element : versions) {
            if (!element.isJsonObject()) {
                continue;
            }
            Candidate candidate = validateCandidate(element.getAsJsonObject(), minecraftVersion);
            if (candidate == null) {
                continue;
            }
            if (seenVersions.add(candidate.normalizedVersion())) {
                compatibleReleases.add(candidate.normalizedVersion());
            }
            if (latest == null || versionComparator.isNewer(candidate.normalizedVersion(), latest.normalizedVersion())) {
                latest = candidate;
            }
        }

        if (latest == null) {
            return UpdateResult.noCompatibleRelease(minecraftVersion);
        }
        return UpdateResult.releaseFound(
                minecraftVersion,
                latest.normalizedVersion(),
                compatibleReleases,
                latest.versionId(),
                latest.primaryFilename(),
                latest.downloadUrl(),
                latest.versionPageUrl());
    }

    private Candidate validateCandidate(JsonObject version, String minecraftVersion) {
        if (!"release".equals(stringField(version, "version_type"))) {
            return null;
        }
        if (!containsExactString(version.get("game_versions"), minecraftVersion)) {
            return null;
        }
        JsonElement loaders = version.get("loaders");
        if (loaders != null && !loaders.isJsonNull() && !containsAnySupportedLoader(loaders)) {
            return null;
        }

        String normalizedVersion = versionComparator.normalizeForMinecraft(
                stringField(version, "version_number"),
                minecraftVersion);
        if (normalizedVersion == null) {
            return null;
        }

        String versionId = stringField(version, "id");
        if (!isSafeIdentifier(versionId)) {
            return null;
        }

        PrimaryJar primaryJar = selectPrimaryJar(version.get("files"));
        if (primaryJar == null) {
            return null;
        }

        String versionPageUrl = VERSION_PAGE_PREFIX + versionId;
        if (!isValidHttpsUrl(versionPageUrl, Set.of("modrinth.com"))) {
            return null;
        }

        return new Candidate(
                normalizedVersion,
                versionId,
                primaryJar.filename(),
                primaryJar.url(),
                versionPageUrl);
    }

    private static boolean containsExactString(JsonElement arrayElement, String expected) {
        if (arrayElement == null || !arrayElement.isJsonArray()) {
            return false;
        }
        for (JsonElement item : arrayElement.getAsJsonArray()) {
            if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString() && expected.equals(item.getAsString())) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAnySupportedLoader(JsonElement arrayElement) {
        if (!arrayElement.isJsonArray()) {
            return false;
        }
        JsonArray array = arrayElement.getAsJsonArray();
        if (array.isEmpty()) {
            return false;
        }
        for (JsonElement item : array) {
            if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()
                    && SUPPORTED_SERVER_LOADERS.contains(item.getAsString())) {
                return true;
            }
        }
        return false;
    }

    private static PrimaryJar selectPrimaryJar(JsonElement filesElement) {
        if (filesElement == null || !filesElement.isJsonArray()) {
            return null;
        }
        JsonArray files = filesElement.getAsJsonArray();
        if (files.isEmpty()) {
            return null;
        }

        JsonObject fallback = null;
        for (JsonElement fileElement : files) {
            if (!fileElement.isJsonObject()) {
                continue;
            }
            JsonObject fileObj = fileElement.getAsJsonObject();
            if (booleanField(fileObj, "primary")) {
                PrimaryJar jar = parseJarFile(fileObj);
                if (jar != null) {
                    return jar;
                }
            } else if (fallback == null) {
                fallback = fileObj;
            }
        }
        return fallback == null ? null : parseJarFile(fallback);
    }

    private static PrimaryJar parseJarFile(JsonObject fileObj) {
        String filename = stringField(fileObj, "filename");
        String url = stringField(fileObj, "url");
        if (!isSafeJarFilename(filename) || !isValidHttpsUrl(url, ALLOWED_DOWNLOAD_HOSTS)) {
            return null;
        }
        return new PrimaryJar(filename, url);
    }

    private static boolean isSafeIdentifier(String id) {
        if (id == null || id.isBlank() || id.length() > 64) {
            return false;
        }
        for (int i = 0; i < id.length(); i++) {
            char ch = id.charAt(i);
            boolean alnum = (ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9');
            if (!alnum && ch != '-' && ch != '_') {
                return false;
            }
        }
        return true;
    }

    private static boolean isSafeJarFilename(String filename) {
        if (filename == null || filename.isBlank() || !filename.endsWith(".jar")) {
            return false;
        }
        if (filename.endsWith("-sources.jar") || filename.endsWith("-javadoc.jar") || filename.endsWith("-dev.jar")) {
            return false;
        }
        return filename.indexOf('/') < 0 && filename.indexOf('\\') < 0 && !filename.contains("..");
    }

    private static boolean isValidHttpsUrl(String url, Set<String> allowedHosts) {
        if (url == null || url.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            return "https".equalsIgnoreCase(scheme)
                    && host != null
                    && allowedHosts.contains(host.toLowerCase(java.util.Locale.ROOT))
                    && uri.getRawPath() != null
                    && !uri.getRawPath().isEmpty();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String stringField(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString()
                : null;
    }

    private static boolean booleanField(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()
                && element.getAsBoolean();
    }

    private record PrimaryJar(String filename, String url) {
    }

    private record Candidate(
            String normalizedVersion,
            String versionId,
            String primaryFilename,
            String downloadUrl,
            String versionPageUrl) {
    }
}
