package com.darkspirit69.jadebridge.legacy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tracks observed effect clocks for Jade protocol eras that carry update/add timestamps.
 * This Java-only helper is shared by the exact-version adapters and has no server linkage.
 */
public final class JadeEffectTimeTracker<K, T> {
    private static final int MAX_TRACKED_ENTITIES = 4_096;
    private final LinkedHashMap<UUID, Map<K, Snapshot>> entities = new LinkedHashMap<>(64, 0.75f, true);

    public synchronized List<TimedValue<T>> update(UUID entityId, Collection<Observation<K, T>> observations,
                                                   long currentTimeMillis) {
        if (entityId == null || observations == null) {
            throw new IllegalArgumentException("Entity id and effect observations are required");
        }
        Map<K, Snapshot> previous = entities.computeIfAbsent(entityId, ignored -> new HashMap<>());
        Set<K> activeKeys = new HashSet<>();
        List<TimedValue<T>> result = new ArrayList<>(observations.size());
        for (Observation<K, T> observation : observations) {
            if (observation == null || observation.key() == null || observation.value() == null) {
                throw new IllegalArgumentException("Effect observations must be non-null");
            }
            activeKeys.add(observation.key());
            Snapshot before = previous.get(observation.key());
            boolean refreshed = before == null
                    || observation.duration() > before.duration
                    || observation.amplifier() != before.amplifier
                    || observation.ambient() != before.ambient;
            long updateTime = refreshed ? currentTimeMillis : before.updateTime;
            long addTime = before == null ? currentTimeMillis : before.addTime;
            previous.put(observation.key(), new Snapshot(observation.duration(), observation.amplifier(),
                    observation.ambient(), updateTime, addTime));
            result.add(new TimedValue<>(observation.value(), updateTime, addTime));
        }
        previous.keySet().removeIf(key -> !activeKeys.contains(key));
        while (entities.size() > MAX_TRACKED_ENTITIES) {
            entities.remove(entities.keySet().iterator().next());
        }
        return List.copyOf(result);
    }

    public synchronized void clearEntity(UUID entityId) {
        if (entityId != null) {
            entities.remove(entityId);
        }
    }

    public synchronized void clear() {
        entities.clear();
    }

    public record Observation<K, T>(K key, int duration, int amplifier, boolean ambient, T value) { }

    public record TimedValue<T>(T value, long updateTime, long addTime) { }

    private record Snapshot(int duration, int amplifier, boolean ambient, long updateTime, long addTime) { }
}
