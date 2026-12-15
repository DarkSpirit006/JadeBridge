package com.darkspirit69.jadebridge.bukkit.era26_4;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.protocol.ProviderValueCodecs;
import com.darkspirit69.jadebridge.provider.BukkitEntityProvider;
import java.util.Optional;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ZombieVillager;

/** Jade 26.4 {@code minecraft:zombie_villager}; guards the throwing Bukkit conversion getter. */
public final class ZombieVillagerProvider implements BukkitEntityProvider {
    public static final ResourceId UID = ResourceId.parse("minecraft:zombie_villager");
    public static final ZombieVillagerProvider INSTANCE = new ZombieVillagerProvider();

    private ZombieVillagerProvider() {
    }

    @Override
    public ResourceId uid() {
        return UID;
    }

    @Override
    public boolean shouldRequestData(Entity entity) {
        return entity instanceof ZombieVillager zombie && zombie.isConverting();
    }

    @Override
    public Optional<byte[]> streamData(Entity entity) {
        if (!(entity instanceof ZombieVillager zombie) || !zombie.isConverting()) {
            return Optional.empty();
        }
        int time = zombie.getConversionTime();
        return time > 0 ? Optional.of(ProviderValueCodecs.varInt(time)) : Optional.empty();
    }
}
