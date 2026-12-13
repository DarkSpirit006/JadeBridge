package com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol;

import java.util.Optional;
import java.util.function.Predicate;

/** Allow-list and permission metadata for the small provider set advertised by this adapter. */
public final class LegacyEntityProviderPolicy {
    public static final Provider MOB_GROWTH = new Provider(
            Jade15EntityRequestCodec.MOB_GROWTH_PROVIDER_INDEX,
            Jade15EntityResponseCodec.MOB_GROWTH_PROVIDER_ID,
            null);

    private LegacyEntityProviderPolicy() {
    }

    public static Optional<Provider> byWireIndex(int index) {
        return index == MOB_GROWTH.wireIndex() ? Optional.of(MOB_GROWTH) : Optional.empty();
    }

    /** Jade 15.11.1 MobGrowthProvider serializes -AgeableMob.getAge() for babies only. */
    public static Integer mobGrowthTicksFromAge(int age) {
        return age < 0 && age != Integer.MIN_VALUE ? -age : null;
    }

    /** Jade's Tadpole registration serializes positive ticks remaining until adulthood. */
    public static Integer mobGrowthTicksFromTadpole(int ticksLeft) {
        return ticksLeft > 0 ? ticksLeft : null;
    }

    /** A null requiredPermission means the same public access Jade 15.11.1 assigns this provider. */
    public record Provider(int wireIndex, String id, String requiredPermission) {
        public boolean isAllowed(Predicate<String> hasPermission) {
            return requiredPermission == null || (hasPermission != null && hasPermission.test(requiredPermission));
        }
    }
}
