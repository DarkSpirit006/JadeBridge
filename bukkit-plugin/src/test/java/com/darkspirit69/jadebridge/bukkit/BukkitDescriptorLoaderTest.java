package com.darkspirit69.jadebridge.bukkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.compat.ArtifactKind;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class BukkitDescriptorLoaderTest {
    private static final String SYNTHETIC_BUILD = "0123456789abcdef0123456789abcdef01234567";
    private static final String ERA = "synthetic-b2-test";
    private static final Set<String> SYNTHETIC_ERAS = Set.of(ERA);

    @Test
    void exactSyntheticCoordinateLoadsOneBoundedMetadataEnvelope() throws Exception {
        AdapterCoordinate coordinate = coordinate("26.4", 1, 25, "synthetic-jade-26_4");
        try (URLClassLoader fixtures = fixtures("valid-26_4")) {
            var result = new BukkitDescriptorLoader(fixtures, SYNTHETIC_ERAS)
                    .load(coordinate, observed("26.4", 1, 25));
            assertNull(result.rejectionReason());
            assertEquals(coordinate, result.descriptorSet().coordinate());
            assertEquals("descriptors-26.4-synthetic-b2-test.properties",
                    result.descriptorSet().resourceName());
            assertEquals("c1619d55a391ee425ef8a2599eb45d8aecf7c1d835cdfc9bc94a8a5514d03888",
                    result.descriptorSet().sha256());
            assertEquals(0, result.descriptorSet().capabilityCount());
        }
    }

    @Test
    void oneTwentyOneElevenR0OneAndR0TwoAreNotEquivalent() throws Exception {
        AdapterCoordinate r01 = coordinate("1.21.11", 1, 21, "synthetic-jade-1_21_11");
        AdapterCoordinate r02 = coordinate("1.21.11", 2, 21, "synthetic-jade-1_21_11");
        assertNotEquals(r01, r02);
        assertNotEquals(r01.canonicalKey(), r02.canonicalKey());
        try (URLClassLoader first = fixtures("valid-1_21_11-r0_1");
                URLClassLoader second = fixtures("valid-1_21_11-r0_2")) {
            var loader1 = new BukkitDescriptorLoader(first, SYNTHETIC_ERAS);
            assertEquals("5e0918ee816106789155eb755d74b17c9a632cc33e3e237292e986b34816ce33",
                    loader1.load(r01, observed("1.21.11", 1, 21)).descriptorSet().sha256());
            var wrongRevision = loader1.load(r02, observed("1.21.11", 2, 21));
            assertRejected(wrongRevision, "raw API revision");
            assertEquals("01ab6b6aae6ae253e74a5335df5b8b2aa040046566c653e85310c3213682d569",
                    new BukkitDescriptorLoader(second, SYNTHETIC_ERAS)
                            .load(r02, observed("1.21.11", 2, 21)).descriptorSet().sha256());
        }
    }

    @Test
    void missingDuplicateMalformedAndMultipleRecordInputsAllFailClosed() throws Exception {
        AdapterCoordinate coordinate = coordinate("26.4", 1, 25, "synthetic-jade-26_4");
        try (URLClassLoader empty = new URLClassLoader(new URL[0], null)) {
            assertRejected(new BukkitDescriptorLoader(empty, SYNTHETIC_ERAS)
                    .load(coordinate, observed("26.4", 1, 25)), "found 0");
        }
        try (URLClassLoader duplicate = fixtures("valid-26_4", "duplicate-26_4")) {
            assertRejected(new BukkitDescriptorLoader(duplicate, SYNTHETIC_ERAS)
                    .load(coordinate, observed("26.4", 1, 25)), "found 2");
        }
        assertFixtureRejected("malformed-unicode", coordinate, "Malformed descriptor resource");
        assertFixtureRejected("duplicate-key", coordinate, "duplicate property");
        assertFixtureRejected("multiple-records", coordinate, "record count");
        assertFixtureRejected("extra-record", coordinate, "schema mismatch");
        assertFixtureRejected("unexpected-capability", coordinate, "capability count");
    }

    @Test
    void unknownEraUnknownSchemaAndVersionOrRuntimeDisagreementFailClosed() throws Exception {
        AdapterCoordinate coordinate = coordinate("26.4", 1, 25, "synthetic-jade-26_4");
        try (URLClassLoader valid = fixtures("valid-26_4")) {
            assertRejected(BukkitDescriptorLoader.failClosed(valid)
                    .load(coordinate, observed("26.4", 1, 25)), "Unknown descriptor mapping era");
            assertRejected(new BukkitDescriptorLoader(valid, SYNTHETIC_ERAS)
                    .load(coordinate, observed("26.3", 1, 25)), "Observed runtime coordinate");
            assertRejected(new BukkitDescriptorLoader(valid, SYNTHETIC_ERAS)
                    .load(coordinate, observed("26.4", 2, 25)), "Observed runtime coordinate");
            assertRejected(new BukkitDescriptorLoader(valid, SYNTHETIC_ERAS)
                    .load(coordinate, observed("26.4", 1, 21)), "below coordinate floor");
        }
        assertFixtureRejected("unknown-era", coordinate, "descriptor mapping era");
        assertFixtureRejected("unknown-schema", coordinate, "descriptor schema");
        assertFixtureRejected("wrong-version", coordinate, "Minecraft version");
    }

    @Test
    void productionMainResourcesContainNoDescriptorFiles() throws Exception {
        Path resources = Path.of("src", "main", "resources");
        assertTrue(Files.isDirectory(resources));
        try (Stream<Path> paths = Files.walk(resources)) {
            List<Path> descriptors = paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().matches("descriptors-.*\\.properties"))
                    .toList();
            assertEquals(List.of(), descriptors, "Production descriptors must remain unpopulated");
        }
    }

    private static void assertFixtureRejected(String fixture, AdapterCoordinate coordinate, String expected)
            throws Exception {
        try (URLClassLoader fixtures = fixtures(fixture)) {
            var result = new BukkitDescriptorLoader(fixtures, SYNTHETIC_ERAS)
                    .load(coordinate, observed("26.4", 1, 25));
            assertRejected(result, expected);
        }
    }

    private static void assertRejected(BukkitDescriptorLoader.LoadResult result, String expected) {
        assertNull(result.descriptorSet());
        assertNotNull(result.rejectionReason());
        assertTrue(result.rejectionReason().contains(expected), result.rejectionReason());
        assertFalse(result.rejectionReason().contains("\n"), result.rejectionReason());
        assertTrue(result.rejectionReason().endsWith("adapter activation is denied."));
    }

    private static URLClassLoader fixtures(String... cases) {
        URL[] roots = new URL[cases.length];
        for (int index = 0; index < cases.length; index++) {
            roots[index] = BukkitDescriptorLoaderTest.class.getResource(
                    "/synthetic-fixtures/" + cases[index] + "/");
            assertNotNull(roots[index], cases[index]);
        }
        return new URLClassLoader(roots, null);
    }

    private static AdapterCoordinate coordinate(String mc, int revision, int javaFloor, String contract) {
        return new AdapterCoordinate(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.SPIGOT, mc,
                mc + "-R0." + revision + "-SNAPSHOT", ERA, contract, javaFloor);
    }

    private static ObservedCoordinate observed(String mc, int revision, int javaFeature) {
        return new ObservedCoordinate(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.SPIGOT, mc,
                mc + "-R0." + revision + "-SNAPSHOT",
                "git-Spigot-" + SYNTHETIC_BUILD + " (MC: " + mc + ")", javaFeature);
    }
}
