package com.darkspirit69.jadebridge.bukkit;

import com.darkspirit69.jadebridge.compat.ArtifactKind;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.util.Map;
import java.util.Objects;

/**
 * Default-denied exact coordinate selector. Absence of a tuple always denies; the only
 * qualified coordinates are the two owner-approved lifecycle baselines (spigot 26.4 and
 * craftbukkit 26.4). The registered class name is data: activation runs in-plugin and no
 * reflective adapter load exists.
 */
public final class BukkitAdapterSelector {
    private static final String LIFECYCLE_ACTIVATOR_CLASS =
            "com.darkspirit69.jadebridge.bukkit.JadeBridgeBukkitPlugin";
    private static final AdapterRegistration SPIGOT_26_4 = new AdapterRegistration(
            new AdapterCoordinate(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.SPIGOT,
                    "26.4", "26.4-R0.1-SNAPSHOT", "26_4", "jade-protocol-9", 21),
            LIFECYCLE_ACTIVATOR_CLASS);
    private static final AdapterRegistration CRAFTBUKKIT_26_4 = new AdapterRegistration(
            new AdapterCoordinate(ArtifactKind.BUKKIT_FAMILY, RuntimePlatform.CRAFTBUKKIT,
                    "26.4", "26.4-R0.1-SNAPSHOT", "26_4", "jade-protocol-9", 21),
            LIFECYCLE_ACTIVATOR_CLASS);
    private static final Map<CoordinateKey, AdapterRegistration> QUALIFIED_ADAPTERS = Map.of(
            new CoordinateKey(RuntimePlatform.SPIGOT, "26.4", "26.4-R0.1-SNAPSHOT"), SPIGOT_26_4,
            new CoordinateKey(RuntimePlatform.CRAFTBUKKIT, "26.4", "26.4-R0.1-SNAPSHOT"),
            CRAFTBUKKIT_26_4);

    private BukkitAdapterSelector() {
    }

    public static Selection select(ObservedCoordinate observed) {
        Objects.requireNonNull(observed, "observed");
        CoordinateKey key = new CoordinateKey(
                observed.family(), observed.minecraftVersion(), observed.apiRevision());
        AdapterRegistration registration = QUALIFIED_ADAPTERS.get(key);
        if (registration == null) {
            return Selection.rejected("No qualified Bukkit-family adapter is registered for "
                    + observed.family() + " Minecraft " + observed.minecraftVersion()
                    + " API " + observed.apiRevision() + " (build " + observed.implementationVersion()
                    + "); no Jade channels were registered.");
        }
        AdapterCoordinate coordinate = registration.coordinate();
        if (observed.javaFeature() < coordinate.javaFloor()) {
            return Selection.rejected("Java " + observed.javaFeature()
                    + " is below the selected adapter's Java " + coordinate.javaFloor() + " floor.");
        }
        if (!PlatformSupportRegistry.current().allows(
                ArtifactKind.BUKKIT_FAMILY, observed.family(), observed.minecraftVersion(), observed.javaFeature())) {
            return Selection.rejected("The evidence registry denies BUKKIT_FAMILY selection for "
                    + observed.family() + " Minecraft " + observed.minecraftVersion() + ".");
        }
        return Selection.allowed(registration);
    }

    public static int registeredAdapterCount() {
        return QUALIFIED_ADAPTERS.size();
    }

    private record CoordinateKey(RuntimePlatform family, String minecraftVersion, String apiRevision) {
    }

    /** Class name is data only; activation runs in-plugin and performs no reflective load. */
    public record AdapterRegistration(AdapterCoordinate coordinate, String className) {
        public AdapterRegistration {
            Objects.requireNonNull(coordinate, "coordinate");
            if (className == null || className.isBlank()) {
                throw new IllegalArgumentException("Selected adapter class name must be explicit");
            }
        }
    }

    public record Selection(AdapterRegistration registration, String rejectionReason) {
        public Selection {
            if ((registration == null) == (rejectionReason == null)) {
                throw new IllegalArgumentException("Selection must be exactly allowed or rejected");
            }
        }

        private static Selection allowed(AdapterRegistration registration) {
            return new Selection(registration, null);
        }

        private static Selection rejected(String reason) {
            return new Selection(null, reason);
        }
    }
}
