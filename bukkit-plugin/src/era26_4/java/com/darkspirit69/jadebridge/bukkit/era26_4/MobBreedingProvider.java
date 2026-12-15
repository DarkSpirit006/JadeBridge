package com.darkspirit69.jadebridge.bukkit.era26_4;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.protocol.ProviderValueCodecs;
import com.darkspirit69.jadebridge.provider.BukkitEntityProvider;
import java.util.Optional;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;

/** Jade 26.4 animal/villager/allay breeding countdowns, including the 26.1+ love sentinel. */
public final class MobBreedingProvider implements BukkitEntityProvider {
    public static final ResourceId UID = ResourceId.parse("minecraft:mob_breeding");
    public static final MobBreedingProvider INSTANCE = new MobBreedingProvider();
    private static final int IN_LOVE = -1;

    private MobBreedingProvider() {
    }

    @Override
    public ResourceId uid() {
        return UID;
    }

    @Override
    public boolean shouldRequestData(Entity entity) {
        return entity instanceof Animals || entity instanceof Villager || entity instanceof Allay;
    }

    @Override
    public Optional<byte[]> streamData(Entity entity) {
        if (entity instanceof Allay allay) {
            long cooldown = allay.getDuplicationCooldown();
            return cooldown > 0 && cooldown < Integer.MAX_VALUE
                    ? Optional.of(ProviderValueCodecs.varInt((int) cooldown)) : Optional.empty();
        }
        if (entity instanceof Villager villager) {
            return positive(villager.getAge());
        }
        if (entity instanceof Animals animal) {
            boolean loveMode = animal.isLoveMode();
            int loveTicks = animal.getLoveModeTicks();
            if (loveMode != (loveTicks > 0)) {
                throw new IllegalStateException("Inconsistent Bukkit animal love-mode state: "
                        + loveMode + " / " + loveTicks);
            }
            if (loveMode) {
                return Optional.of(ProviderValueCodecs.varInt(IN_LOVE));
            }
            return positive(animal.getAge());
        }
        return Optional.empty();
    }

    private static Optional<byte[]> positive(int ticks) {
        return ticks > 0 ? Optional.of(ProviderValueCodecs.varInt(ticks)) : Optional.empty();
    }
}
