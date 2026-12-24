package com.darkspirit69.jadebridge.universal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class AdapterSelectorTest {
    @Test
    void selectsIsolatedExactTargetPayloadsFor26x121AndPreservesDirect264Adapter() {
        for (String version : List.of("26.1.2", "26.2", "26.3")) {
            var selection = AdapterSelector.select(version, "Paper", "Paper " + version, 25);
            assertTrue(selection.isPresent(), version);
            assertEquals(version, selection.get().minecraftVersion());
            assertEquals(25, selection.get().minimumJava());
            assertEquals(AdapterSelector.MINECRAFT_26X_PAYLOAD_ADAPTER,
                    selection.get().implementationClass());
            assertFalse(AdapterSelector.select(version, "Paper", "Paper " + version, 21).isPresent());
        }
        assertFalse(AdapterSelector.select("26.1", "Paper", "Paper 26.1", 25).isPresent());
        assertFalse(AdapterSelector.select("26.1.1", "Paper", "Paper 26.1.1", 25).isPresent());
    }

    @Test
    void selectsOnlyExactPaper264OnJava25() {
        var selected = AdapterSelector.select("26.4", "Paper", "Paper 26.4-58", 25);
        assertTrue(selected.isPresent());
        assertEquals("26.4", selected.get().minecraftVersion());
        assertEquals(ServerPlatform.PAPER, selected.get().platform());
        assertEquals(25, selected.get().minimumJava());
        assertEquals(AdapterSelector.MINECRAFT_264_ADAPTER, selected.get().implementationClass());
    }

    @Test
    void selectsExactPaper2641OnJava25Only() {
        var selected = AdapterSelector.select("26.4.1", "Paper", "Paper 26.4.1", 25);
        assertTrue(selected.isPresent());
        assertEquals("26.4.1", selected.get().minecraftVersion());
        assertEquals(ServerPlatform.PAPER, selected.get().platform());
        assertEquals(25, selected.get().minimumJava());
        assertEquals(AdapterSelector.MINECRAFT_264_ADAPTER, selected.get().implementationClass());
        assertFalse(AdapterSelector.select("26.4.1", "Paper", "Paper 26.4.1", 21).isPresent());
        assertTrue(AdapterSelector.unsupportedReason("26.4.1", "Paper", 21)
                .contains("requires Java 25"));
        assertFalse(AdapterSelector.select("26.4.1", "Purpur", "Purpur 26.4.1", 25).isPresent());
        assertFalse(AdapterSelector.select("26.4.1", "Folia", "Folia 26.4.1", 25).isPresent());
    }

    @Test
    void selectsTheExactLegacyAdaptersOnPaperWithJava21OrNewer() {
        for (int javaFeature : List.of(21, 25)) {
            var jade151 = AdapterSelector.select("1.21", "Paper", "Paper 1.21-130", javaFeature);
            assertTrue(jade151.isPresent(), "Java " + javaFeature);
            assertEquals("1.21", jade151.get().minecraftVersion());
            assertEquals(ServerPlatform.PAPER, jade151.get().platform());
            assertEquals(21, jade151.get().minimumJava());
            assertEquals(AdapterSelector.MINECRAFT_1210_ADAPTER, jade151.get().implementationClass());

            var jade1511 = AdapterSelector.select("1.21.1", "Paper", "Paper 1.21.1", javaFeature);
            assertTrue(jade1511.isPresent(), "Java " + javaFeature);
            assertEquals("1.21.1", jade1511.get().minecraftVersion());
            assertEquals(AdapterSelector.MINECRAFT_1211_ADAPTER, jade1511.get().implementationClass());
        }
        assertFalse(AdapterSelector.select("1.21", "Paper", "Paper 1.21", 20).isPresent());
        assertTrue(AdapterSelector.unsupportedReason("1.21", "Paper", 20)
                .contains("requires Java 21 or newer"));
    }

    @Test
    void selectsJade16AdapterOnlyForExactPaper1213AndJava21OrNewer() {
        for (int javaFeature : List.of(21, 25)) {
            var selected = AdapterSelector.select("1.21.3", "Paper", "Paper 1.21.3", javaFeature);
            assertTrue(selected.isPresent(), "Java " + javaFeature);
            assertEquals("1.21.3", selected.get().minecraftVersion());
            assertEquals(21, selected.get().minimumJava());
            assertEquals(AdapterSelector.MINECRAFT_1213_ADAPTER, selected.get().implementationClass());
        }
        assertFalse(AdapterSelector.select("1.21.3", "Purpur", "Purpur 1.21.3", 21).isPresent());
        assertFalse(AdapterSelector.select("1.21.3", "Paper", "Paper 1.21.3", 20).isPresent());
    }

    @Test
    void selectsEachExactPaper1214Through12111TargetAndRejects1212() {
        for (int minor = 4; minor <= 11; minor++) {
            String version = "1.21." + minor;
            var selection = AdapterSelector.select(version, "Paper", "Paper " + version, 21).orElseThrow();
            assertEquals(version, selection.minecraftVersion());
            assertEquals(ServerPlatform.PAPER, selection.platform());
            assertEquals(21, selection.minimumJava());
            assertTrue(selection.implementationClass().contains("mc1_21_" + minor));
            assertFalse(AdapterSelector.select(version, "Paper", "Paper " + version, 20).isPresent());
        }
        assertFalse(AdapterSelector.select("1.21.2", "Paper", "Paper 1.21.2", 21).isPresent());
    }

    @Test
    void combinedJarSelectionNeverRequestsTheJava25AdapterOnJava21() {
        var selection = AdapterSelector.select("1.21.1", "Paper", "Paper 1.21.1", 21);
        List<String> requests = new ArrayList<>();
        ClassLoader spy = new ClassLoader(AdapterSelectorTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.startsWith("com.darkspirit69.jadebridge.adapter.")) {
                    requests.add(name);
                    throw new ClassNotFoundException("test spy intercepts adapter load");
                }
                return super.loadClass(name, resolve);
            }
        };
        assertThrows(ClassNotFoundException.class, () -> AdapterLoader.load(selection, spy));
        assertEquals(List.of(AdapterSelector.MINECRAFT_1211_ADAPTER), requests);
        assertFalse(requests.contains(AdapterSelector.MINECRAFT_264_ADAPTER));
    }

    @Test
    void rejectsOtherLegacyPlatformsAndJavaLevels() {
        assertFalse(AdapterSelector.select("1.21.1", "Spigot", "Spigot 1.21.1", 21).isPresent());
        assertFalse(AdapterSelector.select("1.21.1", "Purpur", "Purpur 1.21.1", 21).isPresent());
        assertFalse(AdapterSelector.select("1.21.1", "Folia", "Folia 1.21.1", 21).isPresent());
        assertFalse(AdapterSelector.select("1.21.1", "Paper", "Paper 1.21.1", 20).isPresent());
        assertTrue(AdapterSelector.select("1.21.1", "Paper", "Paper 1.21.1", 25).isPresent());
        assertTrue(AdapterSelector.unsupportedReason("1.21.1", "Paper", 20)
                .contains("requires Java 21 or newer"));
    }

    @Test
    void rejectsPatchAndOtherVersionSubstitutions() {
        assertFalse(AdapterSelector.select("26.4.2", "Paper", "Paper 26.4.2", 25).isPresent());
        assertTrue(AdapterSelector.select("1.21.3", "Paper", "Paper 1.21.3", 21).isPresent());
        assertEquals(AdapterSelector.MINECRAFT_26X_PAYLOAD_ADAPTER,
                AdapterSelector.select("26.3", "Paper", "Paper 26.3", 25).orElseThrow().implementationClass());
        String reason = AdapterSelector.unsupportedReason("1.21.4", "Paper", 21);
        assertTrue(reason.contains("1.21, 1.21.1, and 1.21.3 through 1.21.11 Paper/Java 21+"));
        assertTrue(reason.contains("Jade client handshakes, requests, and tooltips remain unverified"));
    }

    @Test
    void everyNonPaperPlatformFailsClosedAcrossTheCurrentTargetCatalogue() {
        List<String> versions = List.of(
                "1.21", "1.21.1", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7",
                "1.21.8", "1.21.9", "1.21.10", "1.21.11", "26.1.2", "26.2", "26.3", "26.4", "26.4.1");
        List<String> platforms = List.of("Purpur", "Folia", "Spigot", "CraftBukkit", "Paper fork");
        for (String version : versions) {
            int javaFeature = version.startsWith("26.") ? 25 : 21;
            for (String platform : platforms) {
                assertFalse(AdapterSelector.select(version, platform,
                        platform + " (MC: " + version + ")", javaFeature).isPresent(),
                        platform + " must remain unsupported for Minecraft " + version);
            }
        }
    }

    @Test
    void unqualifiedPurpurIdentityUsesTheExistingExactFailClosedRejectionMarker() {
        assertEquals(ServerPlatform.PURPUR,
                ServerPlatform.detect("Purpur", "Purpur 26.4 (MC: 26.4), git-Paper base"));
        assertTrue(AdapterSelector.unsupportedReason("26.4", "Purpur", 25)
                .startsWith("No JadeBridge adapter for Minecraft 26.4 on PURPUR."));
    }

    @Test
    void rejectsUnverifiedPlatformsAndJavaLevelsBeforeAdapterLoad() {
        assertFalse(AdapterSelector.select("26.4", "Spigot", "Spigot 26.4", 25).isPresent());
        assertFalse(AdapterSelector.select("26.4", "Purpur", "Purpur 26.4", 25).isPresent());
        assertFalse(AdapterSelector.select("26.4", "Folia", "Folia 26.4", 25).isPresent());
        assertFalse(AdapterSelector.select("26.4", "Paper", "Paper 26.4", 21).isPresent());
        assertTrue(AdapterSelector.unsupportedReason("26.4", "Paper", 21).contains("requires Java 25"));
    }

    @Test
    void rejectedJava21SelectionNeverAsksClassLoaderForJava25Adapter() throws Exception {
        var selection = AdapterSelector.select("26.4", "Paper", "Paper 26.4", 21);
        ClassLoader shouldNotBeUsed = new ClassLoader(null) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                fail("Unexpected eager class load: " + name);
                throw new ClassNotFoundException(name);
            }
        };
        assertTrue(AdapterLoader.load(selection, shouldNotBeUsed).isEmpty());
    }

    @Test
    void loaderRechecksMinimumJavaBeforeTouchingAnAcceptedJava25Selection() throws Exception {
        assumeTrue(Runtime.version().feature() == 21,
                "This guard assertion is specifically for the Java 21 bootstrap runtime");
        var selection = AdapterSelector.select("26.4", "Paper", "Paper 26.4", 25);
        assertTrue(selection.isPresent());
        ClassLoader shouldNotBeUsed = new ClassLoader(null) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                fail("Java " + Runtime.version().feature() + " must not load " + name);
                throw new ClassNotFoundException(name);
            }
        };
        assertTrue(AdapterLoader.load(selection, shouldNotBeUsed).isEmpty());
    }

    @Test
    void detectsForkNamesWithoutLinkingTheirApis() {
        assertEquals(ServerPlatform.PURPUR, ServerPlatform.detect("Purpur", "Purpur (MC: 26.4)"));
        assertEquals(ServerPlatform.FOLIA, ServerPlatform.detect("Folia", "Folia 26.4"));
        assertEquals(ServerPlatform.SPIGOT, ServerPlatform.detect("CraftBukkit", "git-Spigot (MC: 1.21.1)"));
        assertEquals(ServerPlatform.CRAFTBUKKIT, ServerPlatform.detect("CraftBukkit", "CraftBukkit 1.21.1"));
        assertEquals(ServerPlatform.UNKNOWN, ServerPlatform.detect("Paper fork", "Paper-based 26.4"));
        assertEquals(ServerPlatform.UNKNOWN, ServerPlatform.detect(null, null));
        assertFalse(AdapterSelector.select("26.4", "Paper fork", "Paper-based 26.4", 25).isPresent());
    }

    @Test
    void extractsExactMinecraftVersionUsingOnlyBukkitServerStrings() {
        assertEquals("1.21.1", MinecraftVersionDetector.detect(
                "1.21.1-R0.1-SNAPSHOT", "git-Spigot (MC: 1.21.1)"));
        assertEquals("26.4", MinecraftVersionDetector.detect(
                "26.4-R0.1-SNAPSHOT", "Paper build 58 (MC: 26.4)"));
        assertEquals("unknown", MinecraftVersionDetector.detect("not-a-version", "unknown"));
    }

    @Test
    void universalPaperEntryRejectsBukkitFamilyConflictMarker() {
        assertTrue(JadeBridgeUniversalPlugin.paperArtifactConflict("JadeBridgeBukkit"::equals)
                .contains("JadeBridgeBukkit"));
        assertTrue(JadeBridgeUniversalPlugin.paperArtifactConflict("JadeBridgeExperimental"::equals)
                .contains("JadeBridgeExperimental"));
    }

    @Test
    void pluginEntryClassIsJava21AndHasNoPaperOrNmsConstantPoolLinks() throws IOException {
        byte[] bytes = readPluginClass();
        assertEquals(65, ((bytes[6] & 0xff) << 8) | (bytes[7] & 0xff));
        String constantPool = new String(bytes, StandardCharsets.ISO_8859_1);
        assertFalse(constantPool.contains("io/papermc/paper/"));
        assertFalse(constantPool.contains("net/minecraft/"));
        assertFalse(constantPool.contains("org/bukkit/craftbukkit/"));
        assertFalse(constantPool.contains("com/darkspirit69/jadebridge/adapter/mc26_4/Paper264Adapter"));
    }

    private static byte[] readPluginClass() throws IOException {
        String resource = "com/darkspirit69/jadebridge/universal/JadeBridgeUniversalPlugin.class";
        try (InputStream input = AdapterSelectorTest.class.getClassLoader().getResourceAsStream(resource)) {
            if (input == null) {
                throw new IOException(resource + " resource is missing");
            }
            return input.readAllBytes();
        }
    }
}
