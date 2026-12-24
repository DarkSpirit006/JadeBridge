package com.darkspirit69.jadebridge.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class ModrinthUpdateCheckerTest {

    private HttpServer server;
    private AtomicInteger statusCode;
    private AtomicReference<String> responseBody;
    private AtomicReference<URI> lastRequestUri;
    private AtomicInteger requestCount;
    private String baseUrl;

    @BeforeEach
    void startServer() throws IOException {
        statusCode = new AtomicInteger(200);
        responseBody = new AtomicReference<>("[]");
        lastRequestUri = new AtomicReference<>();
        requestCount = new AtomicInteger();

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v2/project/jadebridge/version", exchange -> {
            requestCount.incrementAndGet();
            lastRequestUri.set(exchange.getRequestURI());
            byte[] payload = responseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(statusCode.get(), payload.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(payload);
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v2/project/jadebridge/version";
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private ModrinthReleaseClient newClient() {
        return new ModrinthReleaseClient(
                new VersionComparator(),
                HttpClient.newHttpClient(),
                baseUrl,
                "JadeBridge-Test/1.1.0",
                LoggerFactory.getLogger(ModrinthUpdateCheckerTest.class));
    }

    @Test
    void regressionSelectsLatestCompatibleFor26_3AndNeverHigherPluginVersionTargeting26_4() {
        // Mandatory regression scenario:
        // Installed: 1.2.0 on Minecraft 26.3
        // Modrinth contains:
        //   - 1.2.0+mc26.3 (26.3)
        //   - 1.2.1+mc26.3 (26.3)
        //   - 1.2.0+mc26.4 (26.4)
        //   - 1.3.0+mc26.4 (26.4)
        responseBody.set("""
                [
                  {
                    "id": "ver264_130",
                    "version_number": "1.3.0+mc26.4",
                    "version_type": "release",
                    "game_versions": ["26.4"],
                    "loaders": ["paper", "purpur", "folia"],
                    "files": [{
                      "filename": "JadeBridge-1.3.0-mc26.4.jar",
                      "url": "https://cdn.modrinth.com/data/XeuhYV2X/versions/ver264_130/JadeBridge-1.3.0-mc26.4.jar",
                      "primary": true
                    }]
                  },
                  {
                    "id": "ver264_120",
                    "version_number": "1.2.0+mc26.4",
                    "version_type": "release",
                    "game_versions": ["26.4"],
                    "loaders": ["paper", "purpur", "folia"],
                    "files": [{
                      "filename": "JadeBridge-1.2.0-mc26.4.jar",
                      "url": "https://cdn.modrinth.com/data/XeuhYV2X/versions/ver264_120/JadeBridge-1.2.0-mc26.4.jar",
                      "primary": true
                    }]
                  },
                  {
                    "id": "ver263_121",
                    "version_number": "1.2.1+mc26.3",
                    "version_type": "release",
                    "game_versions": ["26.3"],
                    "loaders": ["paper", "purpur", "folia"],
                    "files": [{
                      "filename": "JadeBridge-1.2.1-mc26.3.jar",
                      "url": "https://cdn.modrinth.com/data/XeuhYV2X/versions/ver263_121/JadeBridge-1.2.1-mc26.3.jar",
                      "primary": true
                    }]
                  },
                  {
                    "id": "ver263_120",
                    "version_number": "1.2.0+mc26.3",
                    "version_type": "release",
                    "game_versions": ["26.3"],
                    "loaders": ["paper", "purpur", "folia"],
                    "files": [{
                      "filename": "JadeBridge-1.2.0-mc26.3.jar",
                      "url": "https://cdn.modrinth.com/data/XeuhYV2X/versions/ver263_120/JadeBridge-1.2.0-mc26.3.jar",
                      "primary": true
                    }]
                  }
                ]
                """);

        ModrinthReleaseClient client = newClient();
        VersionComparator comparator = new VersionComparator();
        UpdateResult result = client.fetchLatestRelease("26.3");

        assertEquals("game_versions=%5B%2226.3%22%5D&include_changelog=false", lastRequestUri.get().getRawQuery());
        assertEquals(UpdateResult.Status.RELEASE_FOUND, result.status());
        assertTrue(result.hasRelease());
        assertEquals("26.3", result.supportedMinecraftVersion());
        assertEquals("1.2.1", result.latestVersion());
        assertEquals(List.of("1.2.1", "1.2.0"), result.releaseVersions());
        assertEquals("ver263_121", result.modrinthVersionId());
        assertEquals("JadeBridge-1.2.1-mc26.3.jar", result.primaryJarFilename());
        assertEquals("https://modrinth.com/project/jadebridge/version/ver263_121", result.versionPageUrl());
        assertTrue(comparator.isNewer(result.latestVersion(), "1.2.0"));
        assertEquals(1, comparator.countVersionsBehind(result.releaseVersions(), "1.2.0", result.latestVersion()));
    }

    @Test
    void upToDateForCurrentMinecraftEvenWhenHigherPluginReleaseExistsForNewerMinecraft() {
        responseBody.set("""
                [
                  {
                    "id": "ver264_130",
                    "version_number": "1.3.0+mc26.4",
                    "version_type": "release",
                    "game_versions": ["26.4"],
                    "loaders": ["paper"],
                    "files": [{
                      "filename": "JadeBridge-1.3.0-mc26.4.jar",
                      "url": "https://cdn.modrinth.com/data/XeuhYV2X/versions/ver264_130/JadeBridge-1.3.0-mc26.4.jar",
                      "primary": true
                    }]
                  },
                  {
                    "id": "edJBSd5J",
                    "version_number": "1.1.0",
                    "version_type": "release",
                    "game_versions": ["26.3"],
                    "loaders": ["folia", "paper", "purpur"],
                    "files": [{
                      "filename": "JadeBridge-1.1.0.jar",
                      "url": "https://cdn.modrinth.com/data/XeuhYV2X/versions/edJBSd5J/JadeBridge-1.1.0.jar",
                      "primary": true
                    }]
                  }
                ]
                """);

        VersionComparator comparator = new VersionComparator();
        UpdateResult result = newClient().fetchLatestRelease("26.3");

        assertEquals(UpdateResult.Status.RELEASE_FOUND, result.status());
        assertEquals("1.1.0", result.latestVersion());
        assertFalse(comparator.isNewer(result.latestVersion(), "1.1.0"));
    }

    @Test
    void filtersOutBetaAlphaPatchPrefixMismatchesAndInvalidFiles() {
        responseBody.set("""
                [
                  {
                    "id": "beta_entry",
                    "version_number": "1.4.0+mc26.1.2",
                    "version_type": "beta",
                    "game_versions": ["26.1.2"],
                    "loaders": ["paper"],
                    "files": [{
                      "filename": "JadeBridge-1.4.0-mc26.1.2.jar",
                      "url": "https://cdn.modrinth.com/data/XeuhYV2X/versions/beta_entry/JadeBridge-1.4.0-mc26.1.2.jar",
                      "primary": true
                    }]
                  },
                  {
                    "id": "wrong_patch",
                    "version_number": "1.4.0+mc26.1.1",
                    "version_type": "release",
                    "game_versions": ["26.1", "26.1.1"],
                    "loaders": ["paper"],
                    "files": [{
                      "filename": "JadeBridge-1.4.0-mc26.1.1.jar",
                      "url": "https://cdn.modrinth.com/data/XeuhYV2X/versions/wrong_patch/JadeBridge-1.4.0-mc26.1.1.jar",
                      "primary": true
                    }]
                  },
                  {
                    "id": "bad_url",
                    "version_number": "1.4.0+mc26.1.2",
                    "version_type": "release",
                    "game_versions": ["26.1.2"],
                    "loaders": ["paper"],
                    "files": [{
                      "filename": "JadeBridge-1.4.0-mc26.1.2.jar",
                      "url": "https://evil.example.com/JadeBridge-1.4.0-mc26.1.2.jar",
                      "primary": true
                    }]
                  }
                ]
                """);

        UpdateResult result = newClient().fetchLatestRelease("26.1.2");
        assertEquals(UpdateResult.Status.NO_COMPATIBLE_RELEASE, result.status());
        assertFalse(result.hasRelease());
        assertEquals("26.1.2", result.supportedMinecraftVersion());
    }

    @Test
    void rejectsReleaseDeclaredOnlyForUnqualifiedServerLoaders() {
        responseBody.set("""
                [{
                  "id": "purpur_only",
                  "version_number": "1.4.0+mc26.1.2",
                  "version_type": "release",
                  "game_versions": ["26.1.2"],
                  "loaders": ["purpur", "folia"],
                  "files": [{
                    "filename": "JadeBridge-1.4.0-mc26.1.2.jar",
                    "url": "https://cdn.modrinth.com/data/XeuhYV2X/versions/purpur_only/JadeBridge-1.4.0-mc26.1.2.jar",
                    "primary": true
                  }]
                }]
                """);

        UpdateResult result = newClient().fetchLatestRelease("26.1.2");
        assertEquals(UpdateResult.Status.NO_COMPATIBLE_RELEASE, result.status());
    }

    @Test
    void handlesHttpErrorsMalformedJsonAndUnsupportedServerVersionSafely() {
        ModrinthReleaseClient client = newClient();

        statusCode.set(503);
        UpdateResult httpFailure = client.fetchLatestRelease("26.3");
        assertEquals(UpdateResult.Status.CHECK_FAILED, httpFailure.status());
        assertFalse(httpFailure.hasRelease());

        statusCode.set(200);
        responseBody.set("{not-an-array}");
        UpdateResult badShape = client.fetchLatestRelease("26.3");
        assertEquals(UpdateResult.Status.CHECK_FAILED, badShape.status());

        responseBody.set("not-json-at-all");
        UpdateResult malformed = client.fetchLatestRelease("26.3");
        assertEquals(UpdateResult.Status.CHECK_FAILED, malformed.status());

        int beforeUnsupported = requestCount.get();
        UpdateResult unsupported = client.fetchLatestRelease("26.4-snapshot-1");
        assertEquals(UpdateResult.Status.UNSUPPORTED_MINECRAFT, unsupported.status());
        assertEquals(beforeUnsupported, requestCount.get());
    }

    @Test
    void updateServiceKeysCacheByExactMinecraftVersionAndRespectsTtl() {
        responseBody.set("""
                [
                  {
                    "id": "v263",
                    "version_number": "1.2.0+mc26.3",
                    "version_type": "release",
                    "game_versions": ["26.3"],
                    "loaders": ["paper"],
                    "files": [{
                      "filename": "JadeBridge-1.2.0-mc26.3.jar",
                      "url": "https://cdn.modrinth.com/data/XeuhYV2X/versions/v263/JadeBridge-1.2.0-mc26.3.jar",
                      "primary": true
                    }]
                  }
                ]
                """);

        AtomicLong now = new AtomicLong(1_000_000L);
        AtomicReference<String> serverMc = new AtomicReference<>("26.3");
        UpdateService service = new UpdateService(
                newClient(),
                new VersionComparator(),
                serverMc::get,
                now::get,
                Runnable::run,
                Runnable::run);

        AtomicReference<UpdateResult> first = new AtomicReference<>();
        service.checkForMinecraftVersion("26.3", first::set);
        assertEquals(UpdateResult.Status.RELEASE_FOUND, first.get().status());
        assertEquals(1, requestCount.get());

        // Cached within 6h for 26.3 -> no second HTTP request
        now.addAndGet(UpdateService.UPDATE_CACHE_MILLIS - 1_000L);
        service.checkForMinecraftVersion("26.3", first::set);
        assertEquals(1, requestCount.get());

        // Different Minecraft version (26.4) must not reuse 26.3's cache entry
        AtomicReference<UpdateResult> for264 = new AtomicReference<>();
        service.checkForMinecraftVersion("26.4", for264::set);
        assertEquals(UpdateResult.Status.NO_COMPATIBLE_RELEASE, for264.get().status());
        assertEquals(2, requestCount.get());

        // No-compatible-release uses the shorter 15m TTL
        now.addAndGet(UpdateService.FAILURE_CACHE_MILLIS + 1_000L);
        service.checkForMinecraftVersion("26.4", for264::set);
        assertEquals(3, requestCount.get());
    }
}
