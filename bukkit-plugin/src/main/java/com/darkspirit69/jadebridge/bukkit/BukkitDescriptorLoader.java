package com.darkspirit69.jadebridge.bukkit;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;

/**
 * Strict B2a descriptor-envelope loader. A filename is only a candidate lookup;
 * the canonical key, redundant fields, schema, known era, and observed runtime
 * coordinate must all agree. B2a admits zero native capability entries.
 */
public final class BukkitDescriptorLoader {
    static final String SCHEMA_VERSION = "1";
    private static final int MAX_RESOURCE_BYTES = 16 * 1024;
    private static final Set<String> ALLOWED_KEYS = Set.of(
            "schemaVersion", "recordCount", "capabilityCount", "coordinate", "artifactKind",
            "family", "minecraftVersion", "apiRevision", "descriptorEra", "jadeContract", "javaFloor");
    private final ClassLoader classLoader;
    private final Set<String> knownMappingEras;

    /** Production entry point: with no qualified mapping eras, every populated era fails closed. */
    public static BukkitDescriptorLoader failClosed(ClassLoader classLoader) {
        return new BukkitDescriptorLoader(classLoader, Set.of());
    }

    BukkitDescriptorLoader(ClassLoader classLoader, Set<String> knownMappingEras) {
        this.classLoader = Objects.requireNonNull(classLoader, "classLoader");
        this.knownMappingEras = Set.copyOf(knownMappingEras);
    }

    public LoadResult load(AdapterCoordinate selected, ObservedCoordinate observed) {
        Objects.requireNonNull(selected, "selected");
        Objects.requireNonNull(observed, "observed");
        try {
            requireRuntimeMatch(selected, observed);
            if (!knownMappingEras.contains(selected.descriptorEra())) {
                throw new DescriptorException(
                        "Unknown descriptor mapping era '" + selected.descriptorEra() + "'");
            }
            String resourceName = selected.descriptorResourceName();
            List<URL> resources = Collections.list(classLoader.getResources(resourceName));
            if (resources.size() != 1) {
                throw new DescriptorException("Expected exactly one descriptor resource '" + resourceName
                        + "' but found " + resources.size());
            }
            byte[] bytes = readBounded(resources.get(0), resourceName);
            StrictProperties properties = parseUtf8Properties(bytes, resourceName);
            verifyProperties(properties, selected, resourceName);
            return LoadResult.accepted(new BukkitDescriptorSet(
                    selected, resourceName, HexFormat.of().formatHex(digest(bytes))));
        } catch (DescriptorException | IOException | RuntimeException exception) {
            String detail = exception instanceof DescriptorException
                    ? exception.getMessage() : exception.getClass().getSimpleName() + ": " + exception.getMessage();
            return LoadResult.rejected("Bukkit descriptor resolution failed for "
                    + selected.canonicalKey() + ": " + singleLine(detail) + "; adapter activation is denied.");
        }
    }

    private static void requireRuntimeMatch(AdapterCoordinate selected, ObservedCoordinate observed)
            throws DescriptorException {
        if (observed.artifactKind() != selected.artifactKind()
                || observed.family() != selected.family()
                || !observed.minecraftVersion().equals(selected.minecraftVersion())
                || !observed.apiRevision().equals(selected.apiRevision())) {
            throw new DescriptorException("Observed runtime coordinate does not exactly match the selected coordinate");
        }
        if (observed.javaFeature() < selected.javaFloor()) {
            throw new DescriptorException("Observed Java " + observed.javaFeature()
                    + " is below coordinate floor " + selected.javaFloor());
        }
    }

    private static byte[] readBounded(URL resource, String resourceName) throws IOException, DescriptorException {
        if (!resource.getProtocol().equals("file") && !resource.getProtocol().equals("jar")) {
            throw new DescriptorException("Descriptor resource '" + resourceName + "' is not a local file/JAR");
        }
        try (InputStream input = resource.openStream()) {
            byte[] bytes = input.readNBytes(MAX_RESOURCE_BYTES + 1);
            if (bytes.length > MAX_RESOURCE_BYTES) {
                throw new DescriptorException("Descriptor resource '" + resourceName + "' exceeds size limit");
            }
            return bytes;
        }
    }

    private static StrictProperties parseUtf8Properties(byte[] bytes, String resourceName)
            throws DescriptorException {
        try {
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
            if (text.indexOf('\0') >= 0) {
                throw new DescriptorException("Descriptor resource '" + resourceName + "' contains NUL");
            }
            StrictProperties properties = new StrictProperties();
            properties.load(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8));
            return properties;
        } catch (IllegalArgumentException | IOException exception) {
            throw new DescriptorException("Malformed descriptor resource '" + resourceName + "': "
                    + exception.getMessage());
        }
    }

    private static void verifyProperties(StrictProperties properties, AdapterCoordinate selected,
            String resourceName) throws DescriptorException {
        Set<String> names = properties.stringPropertyNames();
        if (!names.equals(ALLOWED_KEYS)) {
            List<String> missing = new ArrayList<>(ALLOWED_KEYS);
            missing.removeAll(names);
            List<String> unknown = new ArrayList<>(names);
            unknown.removeAll(ALLOWED_KEYS);
            Collections.sort(missing);
            Collections.sort(unknown);
            throw new DescriptorException("Descriptor schema mismatch in '" + resourceName
                    + "' (missing=" + missing + ", unknown=" + unknown + ")");
        }
        requireValue(properties, "schemaVersion", SCHEMA_VERSION, "descriptor schema");
        requireValue(properties, "recordCount", "1", "descriptor record count");
        requireValue(properties, "capabilityCount", "0", "B2a native capability count");
        requireValue(properties, "artifactKind", selected.artifactKind().name(), "artifact kind");
        requireValue(properties, "family", selected.family().name(), "server family");
        requireValue(properties, "minecraftVersion", selected.minecraftVersion(), "Minecraft version");
        requireValue(properties, "apiRevision", selected.apiRevision(), "raw API revision");
        requireValue(properties, "descriptorEra", selected.descriptorEra(), "descriptor mapping era");
        requireValue(properties, "jadeContract", selected.jadeContract(), "Jade contract");
        requireValue(properties, "javaFloor", Integer.toString(selected.javaFloor()), "Java floor");
        requireValue(properties, "coordinate", selected.canonicalKey(), "canonical coordinate key");
        try {
            AdapterCoordinate decoded = new AdapterCoordinate(
                    com.darkspirit69.jadebridge.compat.ArtifactKind.valueOf(properties.getProperty("artifactKind")),
                    com.darkspirit69.jadebridge.compat.RuntimePlatform.valueOf(properties.getProperty("family")),
                    properties.getProperty("minecraftVersion"), properties.getProperty("apiRevision"),
                    properties.getProperty("descriptorEra"), properties.getProperty("jadeContract"),
                    Integer.parseInt(properties.getProperty("javaFloor")));
            if (!decoded.equals(selected) || !decoded.canonicalKey().equals(properties.getProperty("coordinate"))) {
                throw new DescriptorException("Redundant coordinate fields disagree in '" + resourceName + "'");
            }
        } catch (IllegalArgumentException exception) {
            throw new DescriptorException("Malformed coordinate fields in '" + resourceName + "': "
                    + exception.getMessage());
        }
    }

    private static void requireValue(Properties properties, String key, String expected, String label)
            throws DescriptorException {
        if (!expected.equals(properties.getProperty(key))) {
            throw new DescriptorException("Mismatched " + label + "; expected '" + expected
                    + "' but found '" + properties.getProperty(key) + "'");
        }
    }

    private static String singleLine(String detail) {
        if (detail == null || detail.isBlank()) {
            return "unspecified descriptor error";
        }
        String flattened = detail.replaceAll("\\p{Cntrl}", " ").trim();
        if (flattened.isEmpty()) {
            return "unspecified descriptor error";
        }
        return flattened.length() <= 300 ? flattened : flattened.substring(0, 300) + "...";
    }

    private static byte[] digest(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public record LoadResult(BukkitDescriptorSet descriptorSet, String rejectionReason) {
        public LoadResult {
            if ((descriptorSet == null) == (rejectionReason == null)) {
                throw new IllegalArgumentException("Descriptor load result must be exactly accepted or rejected");
            }
        }

        private static LoadResult accepted(BukkitDescriptorSet descriptorSet) {
            return new LoadResult(descriptorSet, null);
        }

        private static LoadResult rejected(String reason) {
            return new LoadResult(null, reason);
        }
    }

    private static final class DescriptorException extends Exception {
        private static final long serialVersionUID = 1L;

        private DescriptorException(String message) {
            super(message);
        }
    }

    private static final class StrictProperties extends Properties {
        private static final long serialVersionUID = 1L;

        @Override
        public synchronized Object put(Object key, Object value) {
            if (containsKey(key)) {
                throw new IllegalArgumentException("duplicate property '" + key + "'");
            }
            return super.put(key, value);
        }
    }
}
