package com.darkspirit69.jadebridge.bukkit;

import com.darkspirit69.jadebridge.compat.ArtifactKind;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.util.Objects;

/** Complete static-selector coordinate from §7.2; B1 registers no instances. */
public record AdapterCoordinate(
        ArtifactKind artifactKind,
        RuntimePlatform family,
        String minecraftVersion,
        String apiRevision,
        String descriptorEra,
        String jadeContract,
        int javaFloor) {
    public AdapterCoordinate {
        Objects.requireNonNull(artifactKind, "artifactKind");
        Objects.requireNonNull(family, "family");
        if (artifactKind != ArtifactKind.BUKKIT_FAMILY
                || (family != RuntimePlatform.SPIGOT && family != RuntimePlatform.CRAFTBUKKIT)) {
            throw new IllegalArgumentException("AdapterCoordinate is restricted to the Bukkit family");
        }
        requireText(minecraftVersion, "minecraftVersion");
        requireText(apiRevision, "apiRevision");
        requireText(descriptorEra, "descriptorEra");
        requireText(jadeContract, "jadeContract");
        if (javaFloor < 21) {
            throw new IllegalArgumentException("Bukkit-family adapters require Java 21 or newer");
        }
    }

    private static void requireText(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must be explicit");
        }
    }
}
