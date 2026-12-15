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
    void officialSpigotAndCraftBukkitRetainRawApiRevisionAndCrossCheckedMcVersion() {
        var spigot = BukkitCoordinateParser.parse(new ServerIdentity(
                "CraftBukkit", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"), 21);
        assertNotNull(spigot.coordinate());
        assertEquals(ArtifactKind.BUKKIT_FAMILY, spigot.coordinate().artifactKind());
        assertEquals(RuntimePlatform.SPIGOT, spigot.coordinate().family());
        assertEquals("1.21.11", spigot.coordinate().minecraftVersion());
        assertEquals("1.21.11-R0.2-SNAPSHOT", spigot.coordinate().apiRevision());

        var craftBukkit = BukkitCoordinateParser.parse(new ServerIdentity(
                "CraftBukkit", "git-CraftBukkit-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.1)", "1.21.1-R0.1-SNAPSHOT"), 21);
        assertEquals(RuntimePlatform.CRAFTBUKKIT, craftBukkit.coordinate().family());
        assertNull(craftBukkit.rejectionReason());

        // Even a valid official coordinate is denied because B1's static adapter map is empty.
        var selection = BukkitAdapterSelector.select(spigot.coordinate());
        assertNull(selection.registration());
        assertTrue(selection.rejectionReason().contains("No qualified Bukkit-family adapter"));
        assertEquals(0, BukkitAdapterSelector.registeredAdapterCount());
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
    void malformedIdentityApiRevisionMcMismatchAndOldJavaAllReject() {
        assertNull(BukkitCoordinateParser.parse(new ServerIdentity(
                "CraftBukkit", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.10)", "1.21.11-R0.2-SNAPSHOT"), 21)
                .coordinate());
        assertNull(BukkitCoordinateParser.parse(new ServerIdentity(
                "CraftBukkit", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)", "1.21.11"), 21).coordinate());
        assertNull(BukkitCoordinateParser.parse(new ServerIdentity(
                "Spigot", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"), 20)
                .coordinate());
        assertNull(BukkitCoordinateParser.parse(new ServerIdentity(
                "Spigot", "git-Spigot-not-a-build (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"), 21).coordinate());
        assertNull(BukkitCoordinateParser.parse(new ServerIdentity(
                "Spigot", "1.21.11 (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"), 21).coordinate());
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
