package com.darkspirit69.jadebridge.bukkit;

import com.darkspirit69.jadebridge.compat.ArtifactKind;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/** Complete static-selector coordinate from §7.2; no production coordinate is qualified yet. */
public record AdapterCoordinate(
        ArtifactKind artifactKind,
        RuntimePlatform family,
        String minecraftVersion,
        String apiRevision,
        String descriptorEra,
        String jadeContract,
        int javaFloor) {
    private static final Pattern ERA_OR_CONTRACT = Pattern.compile("[a-z0-9][a-z0-9._-]{0,79}");
    private static final Pattern API_REVISION = Pattern.compile("[0-9]+\\.[0-9]+(?:\\.[0-9]+)?-R0\\.[0-9]+-SNAPSHOT");

    public AdapterCoordinate {
        Objects.requireNonNull(artifactKind, "artifactKind");
        Objects.requireNonNull(family, "family");
        if (artifactKind != ArtifactKind.BUKKIT_FAMILY
                || (family != RuntimePlatform.SPIGOT && family != RuntimePlatform.CRAFTBUKKIT)) {
            throw new IllegalArgumentException("AdapterCoordinate is restricted to the Bukkit family");
        }
        requireVersion(minecraftVersion);
        requireText(apiRevision, "apiRevision");
        if (!API_REVISION.matcher(apiRevision).matches()
                || !apiRevision.startsWith(minecraftVersion + "-R0.")) {
            throw new IllegalArgumentException("apiRevision must exactly match <MC>-R0.x-SNAPSHOT");
        }
        requireToken(descriptorEra, "descriptorEra");
        requireToken(jadeContract, "jadeContract");
        if (javaFloor < 21 || javaFloor > 255) {
            throw new IllegalArgumentException("Bukkit-family Java floor must be between 21 and 255");
        }
    }

    /** Unambiguous seven-field key; token validation excludes the delimiter and control characters. */
    public String canonicalKey() {
        return String.join("|", artifactKind.name(), family.name(), minecraftVersion,
                apiRevision, descriptorEra, jadeContract, Integer.toString(javaFloor));
    }

    /** Filename selects a candidate only; every header field is independently verified by the loader. */
    public String descriptorResourceName() {
        return "descriptors-" + minecraftVersion + "-" + descriptorEra + ".properties";
    }

    private static void requireVersion(String value) {
        requireText(value, "minecraftVersion");
        if (!value.matches("[0-9]+\\.[0-9]+(?:\\.[0-9]+)?")) {
            throw new IllegalArgumentException("minecraftVersion must be an exact numeric MC version");
        }
    }

    private static void requireToken(String value, String name) {
        requireText(value, name);
        if (!ERA_OR_CONTRACT.matcher(value.toLowerCase(Locale.ROOT)).matches()
                || !value.equals(value.toLowerCase(Locale.ROOT)) || value.contains("..")) {
            throw new IllegalArgumentException(name + " must be a lowercase bounded identifier");
        }
    }

    private static void requireText(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank() || value.length() > 128) {
            throw new IllegalArgumentException(name + " must be explicit and at most 128 characters");
        }
    }
}
