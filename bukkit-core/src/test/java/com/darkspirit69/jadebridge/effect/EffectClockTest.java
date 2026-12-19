package com.darkspirit69.jadebridge.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EffectClockTest {
    @Test
    void preservesAddTimeAcrossChangesClearsOnQuitAndDefaultsUnobservedToZero() {
        UUID entity = UUID.randomUUID();
        ResourceId speed = ResourceId.parse("minecraft:speed");
        EffectClock clock = new EffectClock();
        assertEquals(0L, clock.addTime(entity, speed));
        clock.added(entity, speed, 10_000L);
        clock.changed(entity, speed, 10_040L);
        assertEquals(10_000L, clock.addTime(entity, speed));
        assertEquals(10_040L, clock.updateTime(entity, speed));
        clock.removed(entity, speed);
        clock.added(entity, speed, 11_000L);
        assertEquals(11_000L, clock.addTime(entity, speed));
        clock.clearEntity(entity);
        assertEquals(0L, clock.addTime(entity, speed));

        EffectClock separate = new EffectClock();
        clock.added(entity, speed, 12_000L);
        assertEquals(0L, separate.updateTime(entity, speed));
    }

    @Test
    void boundsTrackedEntitiesUsingLeastRecentlyUsedEviction() {
        EffectClock clock = new EffectClock();
        ResourceId effect = ResourceId.parse("minecraft:haste");
        UUID first = UUID.randomUUID();
        clock.added(first, effect, 1L);
        for (int i = 1; i <= EffectClock.MAX_TRACKED_ENTITIES; i++) {
            clock.added(UUID.randomUUID(), effect, i);
        }
        assertEquals(EffectClock.MAX_TRACKED_ENTITIES, clock.trackedEntities());
        assertEquals(0L, clock.updateTime(first, effect));
    }
}
