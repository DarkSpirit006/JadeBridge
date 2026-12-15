package com.darkspirit69.jadebridge.bukkit.era26_4;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.protocol.ProviderValueCodecs;
import com.darkspirit69.jadebridge.provider.BukkitEntityProvider;
import java.util.Optional;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Creaking;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

/**
 * Jade 26.4 health absorption stream (EntityHealthAndArmorProvider.java:32-45, 57-58):
 * visible living targets always emit FLOAT(absorption > 0 ? absorption : 0).
 */
public final class EntityHealthProvider implements BukkitEntityProvider {
    public static final ResourceId UID = ResourceId.parse("minecraft:entity_health");
    public static final EntityHealthProvider INSTANCE = new EntityHealthProvider();
    public static final int TOOLTIP_PRIORITY = -8000;

    private EntityHealthProvider() {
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
        return entity instanceof LivingEntity && !(entity instanceof ArmorStand)
                && !(entity instanceof Creaking);
    }

    @Override
    public Optional<byte[]> streamData(Entity entity) {
        if (!shouldRequestData(entity)) {
            return Optional.empty();
        }
        double absorption = ((LivingEntity) entity).getAbsorptionAmount();
        if (!Double.isFinite(absorption)) {
            throw new IllegalStateException("Non-finite Bukkit absorption amount: " + absorption);
        }
        float narrowed = (float) absorption;
        if (!Float.isFinite(narrowed)) {
            throw new IllegalStateException("Bukkit absorption overflows Jade float: " + absorption);
        }
        float emitted = narrowed > 0.0F ? narrowed : 0.0F;
        return Optional.of(ProviderValueCodecs.float32(emitted));
    }
}
