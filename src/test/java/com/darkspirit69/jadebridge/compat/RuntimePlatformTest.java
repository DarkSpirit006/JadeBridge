package com.darkspirit69.jadebridge.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RuntimePlatformTest {

    @Test
    void identifiesPaperFamilyBeforeTargetAdapterSelection() {
        assertEquals(RuntimePlatform.PAPER,
                RuntimePlatform.detect("Paper", "Paper version 26.4-58"));
        assertEquals(RuntimePlatform.PURPUR,
                RuntimePlatform.detect("Purpur", "Purpur (MC: 26.4)"));
        assertEquals(RuntimePlatform.FOLIA,
                RuntimePlatform.detect("Folia", "Folia version 26.4-58"));
    }

    @Test
    void identifiesSpigotFamilyButDoesNotClaimSupport() {
        assertEquals(RuntimePlatform.SPIGOT,
                RuntimePlatform.detect("CraftBukkit", "git-Spigot-abc (MC: 1.21.1)"));
        assertEquals(RuntimePlatform.CRAFTBUKKIT,
                RuntimePlatform.detect("CraftBukkit", "CraftBukkit version 1.21.1"));
        assertFalse(RuntimePlatform.SPIGOT.isSupportedByCurrentPlugin());
        assertFalse(RuntimePlatform.CRAFTBUKKIT.isSupportedByCurrentPlugin());
    }

    @Test
    void onlyPaperFamilyIsAllowedByCurrentDescriptor() {
        assertTrue(RuntimePlatform.PAPER.isSupportedByCurrentPlugin());
        assertTrue(RuntimePlatform.PURPUR.isSupportedByCurrentPlugin());
        assertTrue(RuntimePlatform.FOLIA.isSupportedByCurrentPlugin());
        assertFalse(RuntimePlatform.UNKNOWN.isSupportedByCurrentPlugin());
    }

    @Test
    void handlesMissingMetadataWithoutThrowing() {
        assertEquals(RuntimePlatform.UNKNOWN, RuntimePlatform.detect(null, null));
        assertEquals(RuntimePlatform.UNKNOWN, RuntimePlatform.detect("ExampleServer", "unknown build"));
    }
}
