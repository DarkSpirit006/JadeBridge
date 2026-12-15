package com.darkspirit69.jadebridge.effect;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Instance-scoped Bukkit-UUID/effect-key clocks; unobserved NBT-loaded effects report zero. */
public final class EffectClock {
    public static final int MAX_TRACKED_ENTITIES = 4_096;

    private final LinkedHashMap<UUID, Map<ResourceId, long[]>> entities =
            new LinkedHashMap<>(64, 0.75f, true);

    public synchronized void added(UUID entityId, ResourceId effect, long nowMillis) {
        Objects.requireNonNull(effect, "effect");
        entityTimes(entityId).put(effect, new long[] {nowMillis, nowMillis});
        evictOverflow();
    }

    /** Applies only an overriding CHANGED event; the Bukkit listener filters cancelled/non-overriding events. */
    public synchronized void changed(UUID entityId, ResourceId effect, long nowMillis) {
        Objects.requireNonNull(effect, "effect");
        Map<ResourceId, long[]> times = entityTimes(entityId);
        long[] previous = times.get(effect);
        times.put(effect, new long[] {previous == null ? 0L : previous[0], nowMillis});
        evictOverflow();
    }

    public synchronized void removed(UUID entityId, ResourceId effect) {
        if (entityId == null || effect == null) {
            return;
        }
        Map<ResourceId, long[]> times = entities.get(entityId);
        if (times != null) {
            times.remove(effect);
            if (times.isEmpty()) {
                entities.remove(entityId);
            }
        }
    }

    public synchronized long addTime(UUID entityId, ResourceId effect) {
        long[] value = find(entityId, effect);
        return value == null ? 0L : value[0];
    }

    public synchronized long updateTime(UUID entityId, ResourceId effect) {
        long[] value = find(entityId, effect);
        return value == null ? 0L : value[1];
    }

    public synchronized void clearEntity(UUID entityId) {
        if (entityId != null) {
            entities.remove(entityId);
        }
    }

    public synchronized void clear() {
        entities.clear();
    }

    public synchronized int trackedEntities() {
        return entities.size();
    }

    private long[] find(UUID entityId, ResourceId effect) {
        if (entityId == null || effect == null) {
            return null;
        }
        Map<ResourceId, long[]> times = entities.get(entityId);
        return times == null ? null : times.get(effect);
    }

    private Map<ResourceId, long[]> entityTimes(UUID entityId) {
        return entities.computeIfAbsent(Objects.requireNonNull(entityId, "entityId"), ignored -> new HashMap<>());
    }

    private void evictOverflow() {
        while (entities.size() > MAX_TRACKED_ENTITIES) {
            entities.remove(entities.keySet().iterator().next());
        }
    }
}
