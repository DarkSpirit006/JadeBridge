package com.darkspirit69.jadebridge.util;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.effect.EffectClock;
import java.util.Objects;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.potion.PotionEffectType;
import org.jspecify.annotations.Nullable;

/**
 * Bukkit MONITOR listener feeding one instance-scoped neutral {@link EffectClock}.
 * Bukkit entity UUIDs and effect keys replace NMS weak keys and CraftPotionEffectType.
 */
public final class EffectTimes implements Listener {
    private final EffectClock clock;

    public EffectTimes(EffectClock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent event) {
        if (event.getAction() == EntityPotionEffectEvent.Action.CHANGED && !event.isOverride()) {
            return;
        }
        ResourceId effect = effectId(event.getModifiedType());
        if (effect == null) {
            return;
        }
        var entityId = event.getEntity().getUniqueId();
        long now = System.currentTimeMillis();
        switch (event.getAction()) {
            case ADDED -> clock.added(entityId, effect, now);
            case CHANGED -> clock.changed(entityId, effect, now);
            case REMOVED, CLEARED -> clock.removed(entityId, effect);
            default -> {
            }
        }
    }

    @Nullable
    private static ResourceId effectId(@Nullable PotionEffectType type) {
        if (type == null) {
            return null;
        }
        NamespacedKey key = type.getKey();
        return key == null ? null : ResourceId.of(key.getNamespace(), key.getPath());
    }
}
