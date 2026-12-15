package com.darkspirit69.jadebridge.bukkit;

import com.darkspirit69.jadebridge.compat.ArtifactKind;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.util.Objects;

/** Validated runtime observation before matching an exact qualified adapter coordinate. */
public record ObservedCoordinate(
        ArtifactKind artifactKind,
        RuntimePlatform family,
        String minecraftVersion,
        String apiRevision,
        String implementationVersion,
        int javaFeature) {
    public ObservedCoordinate {
        Objects.requireNonNull(artifactKind, "artifactKind");
        Objects.requireNonNull(family, "family");
        Objects.requireNonNull(minecraftVersion, "minecraftVersion");
        Objects.requireNonNull(apiRevision, "apiRevision");
        Objects.requireNonNull(implementationVersion, "implementationVersion");
    }
}
