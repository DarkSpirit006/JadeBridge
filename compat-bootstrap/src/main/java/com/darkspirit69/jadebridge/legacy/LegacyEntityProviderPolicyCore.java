package com.darkspirit69.jadebridge.legacy;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Shared allow-list and permission metadata for the small entity provider set the
 * 1.21 adapters advertise. Wire indices and ids are pinned literals matching every
 * era's {@code Jade*EntityRequestCodec}/{@code Jade*EntityResponseCodec} constants.
 */
public class LegacyEntityProviderPolicyCore {
    private static final Method TADPOLE_GROWTH_METHOD = findTadpoleGrowthMethod();
    public static final Provider MOB_GROWTH = new Provider(0, "minecraft:mob_growth", null);
    public static final Provider STATUS_EFFECTS = new Provider(1, "minecraft:potion_effects", null);

    protected LegacyEntityProviderPolicyCore() {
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

    /** MobGrowthProvider serializes -AgeableMob.getAge() for babies only. */
    public static Integer mobGrowthTicksFromAge(int age) {
        return age < 0 && age != Integer.MIN_VALUE ? -age : null;
    }

    /** Jade's Tadpole registration serializes positive ticks remaining until adulthood. */
    public static Integer mobGrowthTicksFromTadpole(int ticksLeft) {
        return ticksLeft > 0 ? ticksLeft : null;
    }

    /** Paper visibility is not runtime-verified; reflection is fail-soft if inaccessible. */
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

    /** A null requiredPermission means the same public access Jade assigns this provider. */
    public record Provider(int wireIndex, String id, String requiredPermission) {
        public boolean isAllowed(Predicate<String> hasPermission) {
            return requiredPermission == null || (hasPermission != null && hasPermission.test(requiredPermission));
        }
    }
}
