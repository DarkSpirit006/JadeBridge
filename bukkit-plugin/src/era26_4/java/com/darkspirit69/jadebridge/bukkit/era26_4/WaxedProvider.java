package com.darkspirit69.jadebridge.bukkit.era26_4;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.protocol.ProviderValueCodecs;
import com.darkspirit69.jadebridge.provider.BukkitEntityProvider;
import java.util.Optional;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.Entity;

/**
 * Jade 26.4 {@code minecraft:waxed}: {@code IGNORE_WEATHERING_TICK} is {@code -2L}
 * (Jade e7e78d9 WaxedProvider.java:121; Paper a9c5720 CopperGolem.java.patch:7-10).
 */
public final class WaxedProvider implements BukkitEntityProvider {
    public static final ResourceId UID = ResourceId.parse("minecraft:waxed");
    public static final WaxedProvider INSTANCE = new WaxedProvider();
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
        if (entity instanceof CopperGolem golem && golem.getNextWeatheringTick() == -2L) {
            return Optional.of(ProviderValueCodecs.unit());
        }
        return Optional.empty();
    }
}
