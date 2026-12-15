package com.darkspirit69.jadebridge.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.EvidenceItem;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.EvidenceRecord;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.RegistryEntry;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.SupportTuple;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class PlatformSupportRegistryTest {
    private static final EvidenceItem PASS = EvidenceItem.passed("unit-test evidence fixture");
    private static final EvidenceItem NOT_TESTED = EvidenceItem.notTested("not exercised by this unit-test fixture");

    @Test
    void nonPaperEntryWithLifecycleOnlyEvidenceThrows() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> entry(RuntimePlatform.PURPUR, evidence(NOT_TESTED, NOT_TESTED, NOT_TESTED)));

        assertTrue(failure.getMessage().contains("handshake and requests"));
    }

    @Test
    void nonPaperEntryRequiresHandshakeAndRequestsIndependently() {
        assertThrows(IllegalArgumentException.class,
                () -> entry(RuntimePlatform.SPIGOT, evidence(PASS, NOT_TESTED, NOT_TESTED)));
        assertThrows(IllegalArgumentException.class,
                () -> entry(RuntimePlatform.CRAFTBUKKIT, evidence(NOT_TESTED, PASS, NOT_TESTED)));
    }

    @Test
    void foliaEntryWithoutThreadingPassThrows() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> entry(RuntimePlatform.FOLIA, evidence(PASS, PASS, NOT_TESTED)));

        assertTrue(failure.getMessage().contains("threading"));
    }

    @Test
    void paperLifecycleOnlyEntryStillConstructs() {
        RegistryEntry entry = entry(RuntimePlatform.PAPER, evidence(NOT_TESTED, NOT_TESTED, NOT_TESTED));

        assertEquals(RuntimePlatform.PAPER, entry.tuple().family());
    }

    @Test
    void nonPaperAndFoliaEntriesConstructWhenFamilyGatesPass() {
        RegistryEntry purpur = entry(RuntimePlatform.PURPUR, evidence(PASS, PASS, NOT_TESTED));
        RegistryEntry folia = entry(RuntimePlatform.FOLIA, evidence(PASS, PASS, PASS));

        assertEquals(RuntimePlatform.PURPUR, purpur.tuple().family());
        assertEquals(RuntimePlatform.FOLIA, folia.tuple().family());
    }

    @Test
    void currentRegistryContainsExactlyFifteenPaperEntries() {
        PlatformSupportRegistry registry = PlatformSupportRegistry.current();
        Set<String> expectedVersions = Set.of(
                "1.21", "1.21.1", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7",
                "1.21.8", "1.21.9", "1.21.10", "1.21.11", "26.1.2", "26.2", "26.3", "26.4");

        assertEquals(15, registry.entries().size());
        assertTrue(registry.entries().stream()
                .allMatch(entry -> entry.tuple().family() == RuntimePlatform.PAPER));
        assertEquals(expectedVersions, registry.entries().stream()
                .map(entry -> entry.tuple().minecraftVersion())
                .collect(Collectors.toSet()));
    }

    private static RegistryEntry entry(RuntimePlatform family, EvidenceRecord evidence) {
        return new RegistryEntry(new SupportTuple(family, "unit-test-version", 21), evidence);
    }

    private static EvidenceRecord evidence(
            EvidenceItem handshake,
            EvidenceItem requests,
            EvidenceItem threading) {
        // Visible tooltip behavior remains a separate, non-lifecycle evidence category.
        return new EvidenceRecord(PASS, PASS, PASS, PASS, handshake, requests, NOT_TESTED, threading);
    }
}
