package com.darkspirit69.jadebridge.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class RuntimePlatformTest {
    @Test
    void classifiesRepresentativeServerIdentityStringsInDerivativeFirstOrder() {
        assertEquals(RuntimePlatform.PAPER,
                RuntimePlatform.detect("Paper", "git-Paper-133 (MC: 1.21.1)"));
        assertEquals(RuntimePlatform.PURPUR,
                RuntimePlatform.detect("Purpur", "Purpur (MC: 26.4), git-Paper base"));
        assertEquals(RuntimePlatform.FOLIA,
                RuntimePlatform.detect("Folia", "Folia version 26.4-58; Paper API"));
        assertEquals(RuntimePlatform.SPIGOT,
                RuntimePlatform.detect("CraftBukkit", "git-Spigot-abc (MC: 1.21.1)"));
        assertEquals(RuntimePlatform.CRAFTBUKKIT,
                RuntimePlatform.detect("CraftBukkit", "git-CraftBukkit-abc (MC: 1.21.1)"));
    }

    @Test
    void derivativeMarkersWinWhenIdentityAlsoContainsPaper() {
        assertEquals(RuntimePlatform.PURPUR,
                RuntimePlatform.detect("Purpur", "Paper-derived Purpur server"));
        assertEquals(RuntimePlatform.FOLIA,
                RuntimePlatform.detect("Paper", "Folia version 26.4-58"));
    }

    @Test
    void paperNamePrecedesSpigotAndCraftBukkitMarkersAsSpecified() {
        assertEquals(RuntimePlatform.PAPER,
                RuntimePlatform.detect("Paper", "git-Spigot-abc (MC: 1.21.1)"));
        assertEquals(RuntimePlatform.SPIGOT,
                RuntimePlatform.detect("CraftBukkit", "git-Spigot-abc (MC: 1.21.1)"));
        assertEquals(RuntimePlatform.CRAFTBUKKIT,
                RuntimePlatform.detect("CraftBukkit", "git-CraftBukkit-abc (MC: 1.21.1)"));
    }

    @Test
    void handlesMissingOrUnrecognizedMetadataWithoutThrowing() {
        assertEquals(RuntimePlatform.UNKNOWN, RuntimePlatform.detect(null, null));
        assertEquals(RuntimePlatform.UNKNOWN, RuntimePlatform.detect("ExampleServer", "unknown build"));
        assertEquals(RuntimePlatform.UNKNOWN, RuntimePlatform.detect("Paper fork", "Paper-based implementation"));
    }

    @Test
    void requiresAnExactMinecraftVersionMatch() {
        assertTrue(RuntimePlatform.matchesMinecraftVersion("26.4", "26.4"));
        assertFalse(RuntimePlatform.matchesMinecraftVersion("26.4", "1.21.1"));
        assertFalse(RuntimePlatform.matchesMinecraftVersion("1.21.1", "1.21.10"));
        assertFalse(RuntimePlatform.matchesMinecraftVersion("1.21.0", "1.21"));
        assertFalse(RuntimePlatform.matchesMinecraftVersion(null, "26.4"));
    }

    @Test
    void registryAllowsExactlyFortyTuplesWithTheirJavaFloors() {
        PlatformSupportRegistry registry = PlatformSupportRegistry.current();
        assertEquals(40, registry.entries().size());
        assertTrue(registry.allows(RuntimePlatform.PAPER, "1.21", 21));
        assertTrue(registry.allows(ArtifactKind.PAPER_FAMILY, RuntimePlatform.PAPER, "1.21", 21));
        assertFalse(registry.allows(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.SPIGOT, "1.21", 21));
        assertFalse(registry.allows(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.PAPER, "1.21", 21));
        assertTrue(registry.allows(RuntimePlatform.PAPER, "26.4", 25));
        assertTrue(registry.allows(ArtifactKind.PAPER_FAMILY, RuntimePlatform.PAPER, "26.4", 25));
        assertFalse(registry.allows(RuntimePlatform.PAPER, "26.4", 24));
        assertFalse(registry.allows(RuntimePlatform.PAPER, "1.21.0", 21));
        assertFalse(registry.allows(RuntimePlatform.PAPER, "1.21.2", 25));
        assertFalse(registry.allows(RuntimePlatform.PAPER, "26.4.0", 25));
        assertTrue(registry.allows(RuntimePlatform.PAPER, "26.4.1", 25));
        assertFalse(registry.allows(RuntimePlatform.PAPER, "26.4.1", 24));
        assertTrue(registry.allows(RuntimePlatform.PURPUR, "26.4.1", 25));
        assertFalse(registry.allows(RuntimePlatform.FOLIA, "26.4.1", 25));
        assertTrue(registry.allows(RuntimePlatform.PURPUR, "26.4", 25));
        assertTrue(registry.allows(RuntimePlatform.PURPUR, "1.21", 21));
        assertFalse(registry.allows(RuntimePlatform.PURPUR, "26.4", 24));
        assertTrue(registry.allows(RuntimePlatform.FOLIA, "1.21.4", 21));
        assertFalse(registry.allows(RuntimePlatform.FOLIA, "26.4", 25));
        assertFalse(registry.allows(RuntimePlatform.FOLIA, "1.21.7", 21));
        assertFalse(registry.allows(RuntimePlatform.PURPUR, "99.9", 25));
        assertFalse(registry.allows(RuntimePlatform.SPIGOT, "26.4", 25));
        assertFalse(registry.allows(RuntimePlatform.CRAFTBUKKIT, "26.4", 25));
        assertFalse(registry.allows(RuntimePlatform.UNKNOWN, "26.4", 25));
        assertFalse(registry.allows(null, "26.4", 25));
    }

    @Test
    void evidenceRecordsRequireAllEightFieldsAndPassingRuntimeGates() {
        PlatformSupportRegistry.EvidenceItem passed = PlatformSupportRegistry.EvidenceItem.passed("checked-in evidence");
        PlatformSupportRegistry.EvidenceItem notTested = PlatformSupportRegistry.EvidenceItem.notTested("not yet tested");
        assertThrows(NullPointerException.class, () -> new PlatformSupportRegistry.EvidenceRecord(
                passed, passed, passed, passed, passed, passed, passed, null));
        assertThrows(IllegalArgumentException.class, () -> new PlatformSupportRegistry.RegistryEntry(
                new PlatformSupportRegistry.SupportTuple(
                        ArtifactKind.PAPER_FAMILY, RuntimePlatform.PAPER, "test-version", 21),
                new PlatformSupportRegistry.EvidenceRecord(
                        passed, passed, notTested, passed, notTested, notTested, notTested, notTested)));
        PlatformSupportRegistry.EvidenceRecord complete = new PlatformSupportRegistry.EvidenceRecord(
                passed, passed, passed, passed, notTested, notTested, notTested, notTested);
        PlatformSupportRegistry.RegistryEntry entry = new PlatformSupportRegistry.RegistryEntry(
                new PlatformSupportRegistry.SupportTuple(
                        ArtifactKind.PAPER_FAMILY, RuntimePlatform.PAPER, "test-version", 21), complete);
        assertEquals("test-version", entry.tuple().minecraftVersion());
    }

    @Test
    void preflightClassHasJava21ClassFileVersion() throws IOException {
        byte[] bytes = readClassBytes();
        int majorVersion = ((bytes[6] & 0xff) << 8) | (bytes[7] & 0xff);
        assertEquals(65, majorVersion);
    }

    @Test
    void preflightClassConstantPoolHasNoServerApiOrNmsLinks() throws IOException {
        String constantPoolText = new String(readClassBytes(), StandardCharsets.ISO_8859_1);
        assertFalse(constantPoolText.contains("org/bukkit/"));
        assertFalse(constantPoolText.contains("io/papermc/paper/"));
        assertFalse(constantPoolText.contains("net/minecraft/"));
    }

    private static byte[] readClassBytes() throws IOException {
        try (InputStream input = RuntimePlatform.class.getResourceAsStream("RuntimePlatform.class")) {
            if (input == null) {
                throw new IOException("RuntimePlatform.class resource is missing");
            }
            return input.readAllBytes();
        }
    }
}
