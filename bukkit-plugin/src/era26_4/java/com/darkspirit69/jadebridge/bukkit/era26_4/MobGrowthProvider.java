package com.darkspirit69.jadebridge.bukkit.era26_4;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.protocol.ProviderValueCodecs;
import com.darkspirit69.jadebridge.provider.BukkitEntityProvider;
import java.util.Optional;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Tadpole;

/** Jade 26.4 growth with an explicit vanilla-equivalent allow-list, never all Bukkit Ageable. */
public final class MobGrowthProvider implements BukkitEntityProvider {
    public static final ResourceId UID = ResourceId.parse("minecraft:mob_growth");
    public static final MobGrowthProvider INSTANCE = new MobGrowthProvider();
    private static final int TADPOLE_ADULT_AGE = 24_000;

    private MobGrowthProvider() {
    }

    @Override
    public ResourceId uid() {
        return UID;
    }

    @Override
    public boolean shouldRequestData(Entity entity) {
        if (entity instanceof Animals || entity instanceof AbstractVillager) {
            Ageable ageable = (Ageable) entity;
            return !ageable.isAdult() && !ageable.getAgeLock();
        }
        // Exact Bukkit 26.4 pin exposes Tadpole#getAge but no getAgeLock; see B2 qualification notes.
        return entity instanceof Tadpole;
    }

    @Override
    public Optional<byte[]> streamData(Entity entity) {
        if (entity instanceof Animals || entity instanceof AbstractVillager) {
            return positive(-((Ageable) entity).getAge());
        }
        if (entity instanceof Tadpole tadpole) {
            long remaining = Math.max(0L, TADPOLE_ADULT_AGE - (long) tadpole.getAge());
            if (remaining > Integer.MAX_VALUE) {
                throw new IllegalStateException("Bukkit tadpole age exceeds Jade VarInt countdown range");
            }
            return positive((int) remaining);
        }
        return Optional.empty();
    }

    private static Optional<byte[]> positive(int ticks) {
        return ticks > 0 ? Optional.of(ProviderValueCodecs.varInt(ticks)) : Optional.empty();
    }
}
