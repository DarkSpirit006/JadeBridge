package com.darkspirit69.jadebridge.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class VersionComparatorTest {

    private final VersionComparator comparator = new VersionComparator();

    @Test
    void normalizesPlainAndMcMetadataVersions() {
        assertEquals("1.2.0", comparator.normalize("1.2.0"));
        assertEquals("1.2.0", comparator.normalize("v1.2.0"));
        assertEquals("1.2.0", comparator.normalize("V1.2.0"));
        assertEquals("1.2.0", comparator.normalize(" 1.2.0+mc26.3 "));
        assertEquals("1.2.0", comparator.normalize("1.2.0+mc26.1.2"));
        assertEquals("10.20.30", comparator.normalize("010.020.030+mc26.4"));
    }

    @Test
    void rejectsMalformedOrPrereleaseVersions() {
        assertNull(comparator.normalize(null));
        assertNull(comparator.normalize(""));
        assertNull(comparator.normalize("1.2"));
        assertNull(comparator.normalize("1.2.3.4"));
        assertNull(comparator.normalize("1.2.0-beta.1"));
        assertNull(comparator.normalize("1.2.0-rc1+mc26.3"));
        assertNull(comparator.normalize("1.2.0+build123"));
        assertNull(comparator.normalize("1.2.0+mc"));
        assertNull(comparator.normalize("1.2.0+mc26"));
        assertNull(comparator.normalize("1.2.0+mc26.3-rc1"));
        assertNull(comparator.normalize("pr.42"));
    }

    @Test
    void normalizeForMinecraftEnforcesExactMetadataOrLegacyPlainVersion() {
        assertEquals("1.2.0", comparator.normalizeForMinecraft("1.2.0+mc26.3", "26.3"));
        assertEquals("1.1.0", comparator.normalizeForMinecraft("1.1.0", "26.3"));
        assertEquals("1.2.0", comparator.normalizeForMinecraft("1.2.0+mc26.1.2", "26.1.2"));

        // Mismatched +mc metadata must be rejected even if the caller passes another MC version
        assertNull(comparator.normalizeForMinecraft("1.3.0+mc26.4", "26.3"));
        assertNull(comparator.normalizeForMinecraft("1.2.0+mc26.1.1", "26.1.2"));
        assertNull(comparator.normalizeForMinecraft("1.2.0+mc26.1", "26.1.2"));
        assertNull(comparator.normalizeForMinecraft("1.2.0+mc26.3", "invalid"));
    }

    @Test
    void numericSemVerPrecedenceIgnoresBuildMetadata() {
        assertTrue(comparator.isNewer("1.10.0", "1.2.0"));
        assertTrue(comparator.isNewer("1.2.10+mc26.3", "1.2.9+mc26.3"));
        assertTrue(comparator.isNewer("2.0.0+mc26.4", "1.99.99+mc26.3"));

        // Build metadata never makes equal core versions newer than each other
        assertFalse(comparator.isNewer("1.2.0+mc26.4", "1.2.0"));
        assertFalse(comparator.isNewer("1.2.0+mc26.3", "1.2.0+mc26.3"));
        assertFalse(comparator.isNewer("1.2.0", "1.2.0+mc26.3"));
        assertFalse(comparator.isNewer("1.2.0-beta.1", "1.1.0"));
    }

    @Test
    void countsDistinctCompatibleVersionsBehind() {
        List<String> releases = List.of(
                "1.3.0+mc26.3",
                "1.3.0",
                "1.2.1+mc26.3",
                "1.2.0+mc26.3",
                "1.1.0");
        assertEquals(2, comparator.countVersionsBehind(releases, "1.2.0", "1.3.0"));
        assertEquals(3, comparator.countVersionsBehind(releases, "1.1.0", "1.3.0"));
        assertEquals(0, comparator.countVersionsBehind(releases, "1.3.0", "1.3.0"));
    }

    @Test
    void ordersProjectPreReleaseVersionsBelowTheirRelease() {
        // C9 requirement: 2.0.0-pre.1 < 2.0.0, pre.N ordered numerically.
        assertTrue(comparator.isNewer("2.0.0", "2.0.0-pre.1"));
        assertFalse(comparator.isNewer("2.0.0-pre.1", "2.0.0"));
        assertTrue(comparator.isNewer("2.0.0-pre.2", "2.0.0-pre.1"));
        assertFalse(comparator.isNewer("2.0.0-pre.1", "2.0.0-pre.1"));
        assertTrue(comparator.isNewer("2.0.0-pre.1", "1.99.99"));
        assertEquals("2.0.0-pre.1", comparator.normalize("2.0.0-pre.1"));
        assertEquals("2.0.0-pre.1", comparator.normalize("2.0.0-pre.1+mc26.4"));
        assertEquals("26.4", comparator.parse("2.0.0-pre.1+mc26.4").minecraftBuildMetadata());
        // Other prerelease tag shapes stay rejected (frozen expectations above hold).
        assertNull(comparator.normalize("2.0.0-rc.1"));
        assertNull(comparator.normalize("2.0.0-beta.1"));
    }
}
