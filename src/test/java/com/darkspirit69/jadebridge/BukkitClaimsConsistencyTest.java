package com.darkspirit69.jadebridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.compat.ArtifactKind;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Mechanical claims-vs-registry check: the two claim rows in the README compatibility
 * table and in the claims source (docs/PLATFORM_SUPPORT_REGISTRY.md) must be exactly the
 * two BUKKIT_FAMILY tuples the registry contains, carrying the lifecycle-only wording and
 * its no-client-verification disclaimer.
 */
class BukkitClaimsConsistencyTest {
    private static final String SPIGOT_CLAIM =
            "Spigot 26.4 (bukkit): adapter active — lifecycle evidence, no Jade-client verification";
    private static final String CRAFTBUKKIT_CLAIM =
            "CraftBukkit 26.4 (bukkit): adapter active — lifecycle evidence, no Jade-client verification";
    private static final String CLAIM_MARKER = "(bukkit): adapter active";

    @Test
    void readmeAndRegistryDocClaimRowsMatchTheRegisteredBukkitTuplesExactly() throws IOException {
        List<String> readmeRows = claimRows(readUtf8("README.md"));
        List<String> docRows = claimRows(readUtf8("docs/PLATFORM_SUPPORT_REGISTRY.md"));
        assertEquals(List.of(SPIGOT_CLAIM, CRAFTBUKKIT_CLAIM), readmeRows,
                "README compatibility table must carry exactly the two claim rows");
        assertEquals(List.of(SPIGOT_CLAIM, CRAFTBUKKIT_CLAIM), docRows,
                "claims source must carry exactly the two claim rows");

        Set<String> registryClaims = new LinkedHashSet<>();
        for (var entry : PlatformSupportRegistry.current().entries()) {
            if (entry.tuple().artifactKind() == ArtifactKind.BUKKIT_FAMILY) {
                registryClaims.add(claimFor(entry.tuple().family(), entry.tuple().minecraftVersion()));
            }
        }
        assertEquals(Set.of(SPIGOT_CLAIM, CRAFTBUKKIT_CLAIM), registryClaims,
                "registry Bukkit-family tuples must map one-to-one onto the claim rows");

        for (String claim : registryClaims) {
            assertTrue(claim.contains("no Jade-client verification"),
                    "claim must carry the no-client-verification disclaimer: " + claim);
            assertFalse(claim.toLowerCase(java.util.Locale.ROOT).contains("client verified"),
                    "claim must not assert client verification: " + claim);
        }
    }

    private static String readUtf8(String relative) throws IOException {
        Path path = locateRepositoryFile(relative);
        assertTrue(Files.isRegularFile(path), "missing " + path.toAbsolutePath());
        return Files.readString(path, java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Finds the checkout file regardless of the test JVM working directory. */
    private static Path locateRepositoryFile(String relative) {
        Path candidate = Path.of("").toAbsolutePath();
        while (candidate != null) {
            Path resolved = candidate.resolve(relative);
            if (Files.isRegularFile(resolved)) {
                return resolved;
            }
            candidate = candidate.getParent();
        }
        return Path.of(relative);
    }

    /** Extracts markdown table data rows whose text carries the claim marker, in file order. */
    private static List<String> claimRows(String markdown) {
        List<String> rows = new ArrayList<>();
        for (String line : markdown.split("\n")) {
            if (!line.startsWith("|") || !line.contains(CLAIM_MARKER)) {
                continue;
            }
            String[] cells = line.split("\\|", -1);
            String claim = null;
            for (String cell : cells) {
                if (cell.contains(CLAIM_MARKER)) {
                    claim = cell.trim();
                }
            }
            assertTrue(claim != null, "claim cell not found in row: " + line);
            rows.add(claim);
        }
        return rows;
    }

    private static String claimFor(RuntimePlatform family, String minecraftVersion) {
        String name = family == RuntimePlatform.SPIGOT ? "Spigot" : "CraftBukkit";
        return name + " " + minecraftVersion
                + " (bukkit): adapter active — lifecycle evidence, no Jade-client verification";
    }
}
