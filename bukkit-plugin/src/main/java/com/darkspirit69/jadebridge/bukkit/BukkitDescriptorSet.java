package com.darkspirit69.jadebridge.bukkit;

import java.util.Objects;
import java.util.regex.Pattern;

/** One verified B2a descriptor envelope. Native capability values remain deferred and therefore absent. */
public record BukkitDescriptorSet(AdapterCoordinate coordinate, String resourceName, String sha256) {
    private static final Pattern SHA_256 = Pattern.compile("[0-9a-f]{64}");

    public BukkitDescriptorSet {
        Objects.requireNonNull(coordinate, "coordinate");
        if (!Objects.equals(resourceName, coordinate.descriptorResourceName())) {
            throw new IllegalArgumentException("Descriptor resource name disagrees with its coordinate");
        }
        Objects.requireNonNull(sha256, "sha256");
        if (!SHA_256.matcher(sha256).matches()) {
            throw new IllegalArgumentException("Descriptor digest must be lowercase SHA-256");
        }
    }

    public int capabilityCount() {
        return 0;
    }
}
