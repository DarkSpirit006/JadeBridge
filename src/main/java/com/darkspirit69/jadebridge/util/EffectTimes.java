package com.darkspirit69.jadebridge.util;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.effect.EffectClock;
import java.util.Objects;
import java.util.UUID;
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
        apply(event.getAction(), event.isOverride(), event.getEntity().getUniqueId(),
                effectId(event.getModifiedType()), System.currentTimeMillis());
    }

    void apply(EntityPotionEffectEvent.Action action, boolean override, UUID entityId,
            @Nullable ResourceId effect, long nowMillis) {
        if ((action == EntityPotionEffectEvent.Action.CHANGED && !override) || effect == null) {
            return;
        }
        switch (action) {
            case ADDED -> clock.added(entityId, effect, nowMillis);
            case CHANGED -> clock.changed(entityId, effect, nowMillis);
            // Paper/Spigot fire CLEARED once per old effect. Removing only that key
            // preserves clocks for other effects whose clear event was cancelled.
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
        return key == null ? null : ResourceId.of(key.getNamespace(), key.getKey());
    }
}
