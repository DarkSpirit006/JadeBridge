package com.darkspirit69.jadebridge.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.EvidenceItem;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.EvidenceStatus;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.RegistryEntry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Cross-artifact claim consistency: the checked-in registry, the checked-in docs claims,
 * and the required negative probes must all describe the same 40 qualified cells, and every
 * derivative-family lifecycle claim must carry the exact "lifecycle smoke; not client-verified"
 * wording (client evidence comes from the paper-26.4 wire bot).
 */
class ClaimsConsistencyTest {
    private static final String LIFECYCLE_CLAIM = "lifecycle smoke; not client-verified";

    @Test
    void registryContainsExactlyFortyEntriesWithTheDocumentedFamilySplit()
            throws IOException {
        PlatformSupportRegistry registry = PlatformSupportRegistry.current();
        assertEquals(40, registry.entries().size());

        List<RegistryEntry> paper = entries(registry, RuntimePlatform.PAPER);
        List<RegistryEntry> purpur = entries(registry, RuntimePlatform.PURPUR);
        List<RegistryEntry> folia = entries(registry, RuntimePlatform.FOLIA);
        assertEquals(16, paper.size());
        assertEquals(16, purpur.size());
        assertEquals(8, folia.size());
        assertEquals(40, paper.size() + purpur.size() + folia.size());
    }

    @Test
    void docsClaimsDescribeTheSameFortyQualifiedCells() throws IOException {
        for (String claimDoc : List.of(
                "README.md",
                "docs/PLATFORM_SUPPORT_REGISTRY.md",
                "docs/ARCHITECTURE.md")) {
            String content = readRepositoryFile(claimDoc);
            assertTrue(content.contains("40 qualified cells"),
                    claimDoc + " must claim exactly 40 qualified cells");
            assertTrue(content.contains("Purpur") && content.contains("Folia"),
                    claimDoc + " claim must scope the families it covers");
        }
    }

    @Test
    void everyDerivativeLifecycleClaimIsWordedAsUnverifiedLifecycleSmoke() {
        for (RegistryEntry entry : PlatformSupportRegistry.current().entries()) {
            if (entry.tuple().family() == RuntimePlatform.PAPER) {
                continue;
            }
            for (EvidenceItem item : List.of(
                    entry.evidence().build(),
                    entry.evidence().artifact(),
                    entry.evidence().startup(),
                    entry.evidence().shutdown(),
                    entry.evidence().handshake(),
                    entry.evidence().requests(),
                    entry.evidence().threading())) {
                if (item.status() != EvidenceStatus.PASS) {
                    continue;
                }
                assertTrue(item.reference().contains(LIFECYCLE_CLAIM),
                        entry.tuple() + " claim must be worded \"" + LIFECYCLE_CLAIM + "\": "
                                + item.reference());
            }
        }
    }

    @Test
    void gapAndUnknownProbesStayDefaultDenied() {
        PlatformSupportRegistry registry = PlatformSupportRegistry.current();
        // Folia has no 26.4 or 26.4.1 fixture and no tuple for either: the gap is proven by denial.
        assertFalse(registry.allows(ArtifactKind.PAPER_FAMILY, RuntimePlatform.FOLIA, "26.4", 25));
        assertFalse(registry.allows(RuntimePlatform.FOLIA, "26.4", 25));
        assertFalse(registry.allows(RuntimePlatform.FOLIA, "26.4.1", 25));
        // Unknown derivative versions deny.
        assertFalse(registry.allows(RuntimePlatform.PURPUR, "99.9", 25));
        assertFalse(registry.allows(RuntimePlatform.FOLIA, "1.21.7", 21));
        // Unknown and Bukkit families deny for an otherwise-qualified coordinate.
        assertFalse(registry.allows(RuntimePlatform.UNKNOWN, "1.21.4", 21));
        assertFalse(registry.allows(RuntimePlatform.SPIGOT, "1.21.4", 21));
        assertFalse(registry.allows(RuntimePlatform.CRAFTBUKKIT, "26.3", 25));
        assertFalse(registry.allows(null, "1.21.4", 21));
        // Qualified derivative coordinates allow, with the exact Java floor.
        assertTrue(registry.allows(RuntimePlatform.PURPUR, "1.21.4", 21));
        assertTrue(registry.allows(RuntimePlatform.PURPUR, "26.4.1", 25));
        assertTrue(registry.allows(RuntimePlatform.PAPER, "26.4.1", 25));
        assertTrue(registry.allows(RuntimePlatform.FOLIA, "26.3", 25));
        assertFalse(registry.allows(RuntimePlatform.FOLIA, "26.3", 24));
    }

    @Test
    void derivativeEvidenceRowsCarryFixtureSha256AndSeparatePaperProvenance() {
        for (RegistryEntry entry : PlatformSupportRegistry.current().entries()) {
            if (entry.tuple().family() == RuntimePlatform.PAPER) {
                continue;
            }
            String startup = entry.evidence().startup().reference();
            assertTrue(startup.contains("fixture ") && startup.contains(" SHA-256 "),
                    entry.tuple() + " startup evidence must record the fixture jar SHA-256: " + startup);
            assertTrue(startup.contains("Paper provenance (not a Paper cell): paper-"),
                    entry.tuple() + " startup evidence must record separate Paper provenance: "
                            + startup);
            String artifact = entry.evidence().artifact().reference();
            assertTrue(artifact.contains(" SHA-256 "),
                    entry.tuple() + " artifact evidence must record the fixture jar SHA-256: "
                            + artifact);
        }
    }

    private static List<RegistryEntry> entries(
            PlatformSupportRegistry registry, RuntimePlatform family) {
        return registry.entries().stream()
                .filter(entry -> entry.tuple().family() == family)
                .collect(Collectors.toList());
    }

    private static String readRepositoryFile(String relativePath) throws IOException {
        Path fromProjectDir = Path.of("..").resolve(relativePath);
        Path path = Files.isRegularFile(fromProjectDir) ? fromProjectDir : Path.of(relativePath);
        assertTrue(Files.isRegularFile(path),
                "Claim document not found: " + relativePath + " (looked in " + path.toAbsolutePath()
                        + ")");
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
