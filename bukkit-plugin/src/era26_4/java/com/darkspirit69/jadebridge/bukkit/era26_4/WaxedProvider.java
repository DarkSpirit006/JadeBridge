package com.darkspirit69.jadebridge.bukkit.era26_4;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.protocol.ProviderValueCodecs;
import com.darkspirit69.jadebridge.provider.BukkitEntityProvider;
import java.util.Optional;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.Entity;

/**
 * B2-prep waxed row using the explicitly requested {@code == -1L} predicate.
 * Pinned Jade 26.4 uses {@code IGNORE_WEATHERING_TICK == -2L}; that unresolved
 * semantic conflict is a qualification blocker and no adapter is activated here.
 */
public final class WaxedProvider implements BukkitEntityProvider {
    public static final ResourceId UID = ResourceId.parse("minecraft:waxed");
    public static final WaxedProvider INSTANCE = new WaxedProvider();
    public static final long REQUESTED_WAXED_TICK = -1L;
    public static final long PINNED_JADE_WAXED_TICK = -2L;
    public static final int TOOLTIP_PRIORITY = -10090;

    private WaxedProvider() {
    }

    @Override
    public ResourceId uid() {
        return UID;
    }

    @Override
    public int priority() {
        return TOOLTIP_PRIORITY;
    }

    @Override
    public boolean shouldRequestData(Entity entity) {
        return entity instanceof CopperGolem;
    }

    @Override
    public Optional<byte[]> streamData(Entity entity) {
        if (entity instanceof CopperGolem golem
                && golem.getNextWeatheringTick() == REQUESTED_WAXED_TICK) {
            return Optional.of(ProviderValueCodecs.unit());
        }
        return Optional.empty();
    }
}
