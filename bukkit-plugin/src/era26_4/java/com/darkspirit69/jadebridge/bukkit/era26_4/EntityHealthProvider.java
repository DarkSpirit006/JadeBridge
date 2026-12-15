package com.darkspirit69.jadebridge.bukkit.era26_4;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.protocol.ProviderValueCodecs;
import com.darkspirit69.jadebridge.provider.BukkitEntityProvider;
import java.util.Optional;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Creaking;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

/** B0-R E10 health absorption stream: visible living targets, positive narrowed float only. */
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
        return narrowed > 0.0F ? Optional.of(ProviderValueCodecs.float32(narrowed)) : Optional.empty();
    }
}
