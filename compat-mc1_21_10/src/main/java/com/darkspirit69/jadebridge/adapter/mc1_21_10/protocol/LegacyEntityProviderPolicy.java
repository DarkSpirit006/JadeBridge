package com.darkspirit69.jadebridge.adapter.mc1_21_10.protocol;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.function.Predicate;

/** Allow-list and permission metadata for the small provider set advertised by this adapter. */
public final class LegacyEntityProviderPolicy {
    private static final Method TADPOLE_GROWTH_METHOD = findTadpoleGrowthMethod();
    public static final Provider MOB_GROWTH = new Provider(
            Jade20EntityRequestCodec.MOB_GROWTH_PROVIDER_INDEX,
            Jade20EntityResponseCodec.MOB_GROWTH_PROVIDER_ID,
            null);
    public static final Provider STATUS_EFFECTS = new Provider(
            Jade20EntityRequestCodec.STATUS_EFFECTS_PROVIDER_INDEX,
            Jade20EntityResponseCodec.STATUS_EFFECTS_PROVIDER_ID,
            null);

    private LegacyEntityProviderPolicy() {
    }

    public static Optional<Provider> byWireIndex(int index) {
        if (index == MOB_GROWTH.wireIndex()) {
            return Optional.of(MOB_GROWTH);
        }
        if (index == STATUS_EFFECTS.wireIndex()) {
            return Optional.of(STATUS_EFFECTS);
        }
        return Optional.empty();
    }

    /** Jade 20.1.0 MobGrowthProvider serializes -AgeableMob.getAge() for babies only. */
    public static Integer mobGrowthTicksFromAge(int age) {
        return age < 0 && age != Integer.MIN_VALUE ? -age : null;
    }

    /** Jade's Tadpole registration serializes positive ticks remaining until adulthood. */
    public static Integer mobGrowthTicksFromTadpole(int ticksLeft) {
        return ticksLeft > 0 ? ticksLeft : null;
    }

    /** Paper 1.21.10 visibility is not runtime-verified; reflection is fail-soft if inaccessible. */
    public static int tadpoleTicksLeft(Object tadpole) {
        if (tadpole == null || TADPOLE_GROWTH_METHOD == null) {
            return -1;
        }
        try {
            return ((Number) TADPOLE_GROWTH_METHOD.invoke(tadpole)).intValue();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }

    private static Method findTadpoleGrowthMethod() {
        try {
            Method method = Class.forName("net.minecraft.world.entity.animal.frog.Tadpole")
                    .getDeclaredMethod("getTicksLeftUntilAdult");
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** A null requiredPermission means the same public access Jade 20.1.0 assigns this provider. */
    public record Provider(int wireIndex, String id, String requiredPermission) {
        public boolean isAllowed(Predicate<String> hasPermission) {
            return requiredPermission == null || (hasPermission != null && hasPermission.test(requiredPermission));
        }
    }
}
