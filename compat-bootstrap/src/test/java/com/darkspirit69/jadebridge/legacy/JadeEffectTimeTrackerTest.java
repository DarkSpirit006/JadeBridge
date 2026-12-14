package com.darkspirit69.jadebridge.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JadeEffectTimeTrackerTest {
    private static final UUID ENTITY = UUID.fromString("d928cb32-188a-48b0-bfae-fb161724970d");

    @Test
    void preservesEffectTimestampsAcrossDurationTicksAndResetsOnReapplication() {
        JadeEffectTimeTracker<String, String> tracker = new JadeEffectTimeTracker<>();

        var added = tracker.update(ENTITY, List.of(new JadeEffectTimeTracker.Observation<>(
                "minecraft:speed", 1_200, 1, false, "speed")), 10_000).getFirst();
        assertEquals(10_000, added.updateTime());
        assertEquals(10_000, added.addTime());

        var ticked = tracker.update(ENTITY, List.of(new JadeEffectTimeTracker.Observation<>(
                "minecraft:speed", 1_180, 1, false, "speed")), 10_020).getFirst();
        assertEquals(10_000, ticked.updateTime());
        assertEquals(10_000, ticked.addTime());

        var extended = tracker.update(ENTITY, List.of(new JadeEffectTimeTracker.Observation<>(
                "minecraft:speed", 2_400, 1, false, "speed")), 10_040).getFirst();
        assertEquals(10_040, extended.updateTime());
        assertEquals(10_000, extended.addTime());

        var upgraded = tracker.update(ENTITY, List.of(new JadeEffectTimeTracker.Observation<>(
                "minecraft:speed", 2_390, 2, false, "speed")), 10_041).getFirst();
        assertEquals(10_041, upgraded.updateTime());
        assertEquals(10_000, upgraded.addTime());
    }

    @Test
    void removalReadditionReconnectAndCleanupStartNewEffectClocks() {
        JadeEffectTimeTracker<String, String> tracker = new JadeEffectTimeTracker<>();
        var observation = new JadeEffectTimeTracker.Observation<>("minecraft:haste", 600, 0, false, "haste");
        tracker.update(ENTITY, List.of(observation), 1_000);
        tracker.update(ENTITY, List.of(), 1_100);
        var readded = tracker.update(ENTITY, List.of(observation), 1_200).getFirst();
        assertEquals(1_200, readded.updateTime());
        assertEquals(1_200, readded.addTime());

        tracker.update(ENTITY, List.of(observation), 1_300);
        tracker.clearEntity(ENTITY); // PlayerQuitEvent: discard the previous connection's clock.
        var afterReconnect = tracker.update(ENTITY, List.of(observation), 1_400).getFirst();
        assertEquals(1_400, afterReconnect.updateTime());
        assertEquals(1_400, afterReconnect.addTime());

        tracker.clear(); // Adapter disable cleanup.
        var afterClear = tracker.update(ENTITY, List.of(observation), 1_500).getFirst();
        assertEquals(1_500, afterClear.updateTime());
        assertEquals(1_500, afterClear.addTime());
    }
}
