package com.darkspirit69.jadebridge.compat;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class ArtifactConflictGuardTest {
    @Test
    void bukkitEntryRejectsAnyPaperFamilyMarker() {
        for (String paperMarker : ArtifactConflictGuard.PAPER_PLUGIN_NAMES) {
            String message = ArtifactConflictGuard.bukkitEntryRejection(Set.of(paperMarker)::contains);
            assertTrue(message.contains(paperMarker));
            assertTrue(message.contains("not enabled"));
        }
        assertNull(ArtifactConflictGuard.bukkitEntryRejection(
                Set.of(ArtifactConflictGuard.BUKKIT_PLUGIN_NAME)::contains));
    }

    @Test
    void paperEntryRejectsBukkitMarkerWithoutRejectingItsOwnLane() {
        String message = ArtifactConflictGuard.paperEntryRejection(
                Set.of(ArtifactConflictGuard.BUKKIT_PLUGIN_NAME)::contains);
        assertTrue(message.contains(ArtifactConflictGuard.BUKKIT_PLUGIN_NAME));
        assertTrue(message.contains("Paper-family"));
        assertNull(ArtifactConflictGuard.paperEntryRejection(Set.of("JadeBridge")::contains));
        String legacy = ArtifactConflictGuard.paperEntryRejection(
                Set.of(ArtifactConflictGuard.LEGACY_PLUGIN_NAME)::contains);
        assertTrue(legacy.contains(ArtifactConflictGuard.LEGACY_PLUGIN_NAME));
        assertTrue(legacy.contains("plugins/" + ArtifactConflictGuard.LEGACY_PLUGIN_NAME + "/"));
    }
}
