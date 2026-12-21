package com.darkspirit69.jadebridge.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.EvidenceItem;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.EvidenceRecord;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.RegistryEntry;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.SupportTuple;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class PlatformSupportRegistryTest {
    private static final EvidenceItem PASS = EvidenceItem.passed("unit-test evidence fixture");
    private static final EvidenceItem NOT_TESTED = EvidenceItem.notTested("not exercised by this unit-test fixture");

    @Test
    void nonPaperEntryWithLifecycleOnlyEvidenceThrows() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> entry(ArtifactKind.PAPER_FAMILY, RuntimePlatform.PURPUR,
                        evidence(NOT_TESTED, NOT_TESTED, NOT_TESTED)));

        assertTrue(failure.getMessage().contains("handshake and requests"));
    }

    @Test
    void nonPaperEntryRequiresHandshakeAndRequestsIndependently() {
        assertThrows(IllegalArgumentException.class,
                () -> entry(ArtifactKind.PAPER_FAMILY, RuntimePlatform.PURPUR,
                        evidence(PASS, NOT_TESTED, NOT_TESTED)));
        assertThrows(IllegalArgumentException.class,
                () -> entry(ArtifactKind.PAPER_FAMILY, RuntimePlatform.PURPUR,
                        evidence(NOT_TESTED, PASS, NOT_TESTED)));
    }

    @Test
    void foliaEntryWithoutThreadingPassThrows() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> entry(ArtifactKind.PAPER_FAMILY, RuntimePlatform.FOLIA,
                        evidence(PASS, PASS, NOT_TESTED)));

        assertTrue(failure.getMessage().contains("threading"));
    }

    @Test
    void paperLifecycleOnlyEntryStillConstructs() {
        RegistryEntry entry = entry(ArtifactKind.PAPER_FAMILY, RuntimePlatform.PAPER,
                evidence(NOT_TESTED, NOT_TESTED, NOT_TESTED));

        assertEquals(RuntimePlatform.PAPER, entry.tuple().family());
        assertEquals(ArtifactKind.PAPER_FAMILY, entry.tuple().artifactKind());
    }

    @Test
    void nonPaperAndFoliaEntriesConstructWhenFamilyGatesPass() {
        RegistryEntry purpur = entry(ArtifactKind.PAPER_FAMILY, RuntimePlatform.PURPUR,
                evidence(PASS, PASS, NOT_TESTED));
        RegistryEntry folia = entry(ArtifactKind.PAPER_FAMILY, RuntimePlatform.FOLIA,
                evidence(PASS, PASS, PASS));

        assertEquals(RuntimePlatform.PURPUR, purpur.tuple().family());
        assertEquals(RuntimePlatform.FOLIA, folia.tuple().family());
    }

    @Test
    void bukkitFamilyHelperCannotConstructAnEntryWithoutAllEightEvidencePasses() {
        assertThrows(IllegalArgumentException.class,
                () -> entry(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.SPIGOT,
                        evidence(NOT_TESTED, NOT_TESTED, NOT_TESTED)));
        // Even lifecycle + handshake + requests + threading is insufficient without visible behavior.
        assertThrows(IllegalArgumentException.class,
                () -> entry(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.CRAFTBUKKIT,
                        evidence(PASS, PASS, PASS)));

        EvidenceItem[] fields = {PASS, PASS, PASS, PASS, PASS, PASS, PASS, PASS};
        for (int missing = 0; missing < fields.length; missing++) {
            EvidenceItem[] partial = fields.clone();
            partial[missing] = NOT_TESTED;
            EvidenceRecord incomplete = new EvidenceRecord(
                    partial[0], partial[1], partial[2], partial[3],
                    partial[4], partial[5], partial[6], partial[7]);
            assertThrows(IllegalArgumentException.class,
                    () -> entry(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.SPIGOT, incomplete));
        }
    }

    @Test
    void artifactKindAndFamilyCannotBeCrossWired() {
        assertThrows(IllegalArgumentException.class, () -> new SupportTuple(
                ArtifactKind.PAPER_FAMILY, RuntimePlatform.SPIGOT, "unit-test-version", 21));
        assertThrows(IllegalArgumentException.class, () -> new SupportTuple(
                ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.PAPER, "unit-test-version", 21));
    }

    @Test
    void paperEntryCannotAuthorizeBukkitFamilySelection() {
        RegistryEntry paper = new RegistryEntry(
                new SupportTuple(ArtifactKind.PAPER_FAMILY, RuntimePlatform.PAPER, "shared-version", 21),
                evidence(NOT_TESTED, NOT_TESTED, NOT_TESTED));
        PlatformSupportRegistry registry = new PlatformSupportRegistry(List.of(paper));

        assertTrue(registry.allows(ArtifactKind.PAPER_FAMILY, RuntimePlatform.PAPER, "shared-version", 21));
        assertFalse(registry.allows(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.PAPER, "shared-version", 21));
        assertFalse(registry.allows(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.SPIGOT, "shared-version", 21));
        assertFalse(registry.allows(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.CRAFTBUKKIT, "shared-version", 21));
    }

    @Test
    void fullyEvidencedSyntheticBukkitEntrySelectsOnlyItsExactCoordinate() {
        RegistryEntry bukkit = new RegistryEntry(
                new SupportTuple(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.SPIGOT, "test-bukkit", 21),
                fullEvidence());
        PlatformSupportRegistry registry = new PlatformSupportRegistry(List.of(bukkit));

        assertTrue(registry.allows(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.SPIGOT, "test-bukkit", 21));
        assertFalse(registry.allows(ArtifactKind.PAPER_FAMILY, RuntimePlatform.SPIGOT, "test-bukkit", 21));
        assertFalse(registry.allows(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.CRAFTBUKKIT, "test-bukkit", 21));
        assertFalse(registry.allows(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.SPIGOT, "other-version", 21));
        assertFalse(registry.allows(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.SPIGOT, "test-bukkit", 20));
    }

    @Test
    void currentRegistryContainsExactlyFortyQualifiedFamilyEntries() {
        PlatformSupportRegistry registry = PlatformSupportRegistry.current();
        Set<String> paperVersions = Set.of(
                "1.21", "1.21.1", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7",
                "1.21.8", "1.21.9", "1.21.10", "1.21.11", "26.1.2", "26.2", "26.3", "26.4",
                "26.4.1");
        Set<String> foliaVersions = Set.of(
                "1.21.4", "1.21.5", "1.21.6", "1.21.8", "1.21.11", "26.1.2", "26.2", "26.3");

        assertEquals(40, registry.entries().size());
        assertTrue(registry.entries().stream()
                .allMatch(entry -> entry.tuple().artifactKind() == ArtifactKind.PAPER_FAMILY));
        assertTrue(registry.entries().stream()
                .allMatch(entry -> entry.tuple().family() == RuntimePlatform.PAPER
                        || entry.tuple().family() == RuntimePlatform.PURPUR
                        || entry.tuple().family() == RuntimePlatform.FOLIA));
        assertEquals(paperVersions, registry.entries().stream()
                .filter(entry -> entry.tuple().family() == RuntimePlatform.PAPER)
                .map(entry -> entry.tuple().minecraftVersion())
                .collect(Collectors.toSet()));
        assertEquals(paperVersions, registry.entries().stream()
                .filter(entry -> entry.tuple().family() == RuntimePlatform.PURPUR)
                .map(entry -> entry.tuple().minecraftVersion())
                .collect(Collectors.toSet()));
        assertEquals(foliaVersions, registry.entries().stream()
                .filter(entry -> entry.tuple().family() == RuntimePlatform.FOLIA)
                .map(entry -> entry.tuple().minecraftVersion())
                .collect(Collectors.toSet()));
    }

    private static RegistryEntry entry(
            ArtifactKind artifactKind, RuntimePlatform family, EvidenceRecord evidence) {
        return new RegistryEntry(new SupportTuple(artifactKind, family, "unit-test-version", 21), evidence);
    }

    private static EvidenceRecord evidence(
            EvidenceItem handshake, EvidenceItem requests, EvidenceItem threading) {
        // Visible tooltip behavior remains a separate, non-lifecycle evidence category.
        return new EvidenceRecord(PASS, PASS, PASS, PASS, handshake, requests, NOT_TESTED, threading);
    }

    private static EvidenceRecord fullEvidence() {
        return new EvidenceRecord(PASS, PASS, PASS, PASS, PASS, PASS, PASS, PASS);
    }
}
