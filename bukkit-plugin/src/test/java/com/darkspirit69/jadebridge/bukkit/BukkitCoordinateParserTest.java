package com.darkspirit69.jadebridge.bukkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.compat.ArtifactKind;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import org.junit.jupiter.api.Test;

class BukkitCoordinateParserTest {
    private static final String SYNTHETIC_BUILD_ID = "0123456789abcdef0123456789abcdef01234567";

    @Test
    void capturedModernOfficialIdentitiesParseAndSelectTheRegisteredTuples() {
        // Exact identity strings captured from the pinned 26.4 bootstrap JARs (B3 pass-1).
        var spigot = BukkitCoordinateParser.parse(new ServerIdentity(
                "Spigot", "4678-Spigot-5a3158f-c0953e4 (MC: 26.4)", "26.4-R0.1-SNAPSHOT"), 25);
        assertNotNull(spigot.coordinate());
        assertEquals(ArtifactKind.BUKKIT_FAMILY, spigot.coordinate().artifactKind());
        assertEquals(RuntimePlatform.SPIGOT, spigot.coordinate().family());
        assertEquals("26.4", spigot.coordinate().minecraftVersion());
        assertEquals("26.4-R0.1-SNAPSHOT", spigot.coordinate().apiRevision());
        assertEquals("4678-Spigot-5a3158f-c0953e4 (MC: 26.4)",
                spigot.coordinate().implementationVersion());

        var craftBukkit = BukkitCoordinateParser.parse(new ServerIdentity(
                "CraftBukkit", "4678-Bukkit-c0953e4 (MC: 26.4)", "26.4-R0.1-SNAPSHOT"), 25);
        assertNotNull(craftBukkit.coordinate());
        assertEquals(RuntimePlatform.CRAFTBUKKIT, craftBukkit.coordinate().family());
        assertEquals("26.4", craftBukkit.coordinate().minecraftVersion());
        assertEquals("26.4-R0.1-SNAPSHOT", craftBukkit.coordinate().apiRevision());
        assertEquals("4678-Bukkit-c0953e4 (MC: 26.4)",
                craftBukkit.coordinate().implementationVersion());
        assertNull(craftBukkit.rejectionReason());

        // Both captured coordinates are exactly the two registered tuples.
        var spigotSelection = BukkitAdapterSelector.select(spigot.coordinate());
        assertNotNull(spigotSelection.registration());
        assertNull(spigotSelection.rejectionReason());
        var craftBukkitSelection = BukkitAdapterSelector.select(craftBukkit.coordinate());
        assertNotNull(craftBukkitSelection.registration());
        assertNull(craftBukkitSelection.rejectionReason());
        assertEquals(2, BukkitAdapterSelector.registeredAdapterCount());
    }

    @Test
    void legacyGitFormsStillParseWithFamilyFromTheNameConstant() {
        var spigot = BukkitCoordinateParser.parse(new ServerIdentity(
                "Spigot", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                "1.21.11-R0.2-SNAPSHOT"), 21);
        assertNotNull(spigot.coordinate());
        assertEquals(RuntimePlatform.SPIGOT, spigot.coordinate().family());
        assertEquals("1.21.11", spigot.coordinate().minecraftVersion());
        assertEquals("1.21.11-R0.2-SNAPSHOT", spigot.coordinate().apiRevision());

        var craftBukkit = BukkitCoordinateParser.parse(new ServerIdentity(
                "CraftBukkit", "git-CraftBukkit-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.1)",
                "1.21.1-R0.1-SNAPSHOT"), 21);
        assertNotNull(craftBukkit.coordinate());
        assertEquals(RuntimePlatform.CRAFTBUKKIT, craftBukkit.coordinate().family());
        assertNull(craftBukkit.rejectionReason());

        // Legacy coordinates at unqualified versions still fail closed at the selector.
        var selection = BukkitAdapterSelector.select(spigot.coordinate());
        assertNull(selection.registration());
        assertTrue(selection.rejectionReason().contains("No qualified Bukkit-family adapter"));
        assertEquals(2, BukkitAdapterSelector.registeredAdapterCount());
    }

    @Test
    void paperPurpurFoliaAndCustomDerivativesAreRejectedBeforeOfficialMatching() {
        String[][] ineligible = {
            {"Paper", "Paper 1.21.11-123-" + SYNTHETIC_BUILD_ID.substring(0, 7) + " (MC: 1.21.11)"},
            {"Purpur", "Purpur 1.21.11-2468-" + SYNTHETIC_BUILD_ID.substring(0, 7) + " (MC: 1.21.11)"},
            {"Folia", "Folia 1.21.11-5-" + SYNTHETIC_BUILD_ID.substring(0, 7) + " (MC: 1.21.11)"},
            {"CustomSpigot", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)"},
            {"CraftBukkit", "Paper git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)"}
        };
        for (String[] identity : ineligible) {
            var result = BukkitCoordinateParser.parse(
                    new ServerIdentity(identity[0], identity[1], "1.21.11-R0.2-SNAPSHOT"), 21);
            assertNull(result.coordinate(), identity[0] + " / " + identity[1]);
            assertNotNull(result.rejectionReason());
        }
    }

    @Test
    void crossFamilyPairsGarbageAndTruncatedIdentitiesRejectWithTheOfficialVerdict() {
        String[][] rejected = {
            // The name-declared family must match the version grammar (modern and legacy).
            {"Spigot", "git-CraftBukkit-" + SYNTHETIC_BUILD_ID + " (MC: 26.4)", "26.4-R0.1-SNAPSHOT"},
            {"Spigot", "4678-Bukkit-c0953e4 (MC: 26.4)", "26.4-R0.1-SNAPSHOT"},
            {"CraftBukkit", "4678-Spigot-5a3158f-c0953e4 (MC: 26.4)", "26.4-R0.1-SNAPSHOT"},
            {"CraftBukkit", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 26.4)", "26.4-R0.1-SNAPSHOT"},
            // Garbage.
            {"Spigot", "garbage", "26.4-R0.1-SNAPSHOT"},
            {"Spigot", "4678-Spigot-not-a-build (MC: 26.4)", "26.4-R0.1-SNAPSHOT"},
            {"CraftBukkit", "custom build", "unknown"},
            // Truncated official-shaped strings.
            {"Spigot", "4678-Spigot-5a3158f-c0953e4 (MC: 26.", "26.4-R0.1-SNAPSHOT"},
            {"Spigot", "4678-Spigot-5a3158f-c0953e4", "26.4-R0.1-SNAPSHOT"},
            {"Spigot", "4678-Spigot (MC: 26.4)", "26.4-R0.1-SNAPSHOT"},
            {"CraftBukkit", "4678-Bukkit-c0953e4 (MC: 26.4", "26.4-R0.1-SNAPSHOT"}
        };
        for (String[] identity : rejected) {
            var result = BukkitCoordinateParser.parse(
                    new ServerIdentity(identity[0], identity[1], identity[2]), 25);
            assertNull(result.coordinate(), identity[0] + " / " + identity[1]);
            assertNotNull(result.rejectionReason());
        }

        // Unknown and mismatched identities keep the exact existing verdict text.
        var mismatch = BukkitCoordinateParser.parse(new ServerIdentity(
                "Spigot", "git-CraftBukkit-" + SYNTHETIC_BUILD_ID + " (MC: 26.4)",
                "26.4-R0.1-SNAPSHOT"), 25);
        assertTrue(mismatch.rejectionReason().contains(
                "only exact official Spigot or CraftBukkit coordinates are eligible"));
    }

    @Test
    void malformedIdentityApiRevisionMcMismatchAndOldJavaAllReject() {
        assertNull(BukkitCoordinateParser.parse(new ServerIdentity(
                "Spigot", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.10)",
                "1.21.11-R0.2-SNAPSHOT"), 21).coordinate());
        assertNull(BukkitCoordinateParser.parse(new ServerIdentity(
                "Spigot", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                "1.21.11"), 21).coordinate());
        assertNull(BukkitCoordinateParser.parse(new ServerIdentity(
                "Spigot", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                "1.21.11-R0.2-SNAPSHOT"), 20).coordinate());
        assertNull(BukkitCoordinateParser.parse(new ServerIdentity(
                "Spigot", "git-Spigot-not-a-build (MC: 1.21.11)",
                "1.21.11-R0.2-SNAPSHOT"), 21).coordinate());
        assertNull(BukkitCoordinateParser.parse(new ServerIdentity(
                "Spigot", "1.21.11 (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"), 21).coordinate());
        // The exact MC-component cross-check also applies to the modern official form.
        assertNull(BukkitCoordinateParser.parse(new ServerIdentity(
                "Spigot", "4678-Spigot-5a3158f-c0953e4 (MC: 26.3)",
                "26.4-R0.1-SNAPSHOT"), 25).coordinate());
    }

    @Test
    void adapterCoordinatesCannotBeConstructedForPaperOrWithoutAllEraContractFields() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new AdapterCoordinate(ArtifactKind.PAPER_FAMILY, RuntimePlatform.PAPER,
                        "1.21.11", "1.21.11-R0.2-SNAPSHOT", "21", "jade-21", 21));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new AdapterCoordinate(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.PURPUR,
                        "1.21.11", "1.21.11-R0.2-SNAPSHOT", "21", "jade-21", 21));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new AdapterCoordinate(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.SPIGOT,
                        "1.21.11", " ", "21", "jade-21", 21));
    }
}
