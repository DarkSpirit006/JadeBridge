package com.darkspirit69.jadebridge.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.effect.EffectClock;
import java.util.UUID;
import org.bukkit.event.entity.EntityPotionEffectEvent.Action;
import org.junit.jupiter.api.Test;

class EffectTimesTest {
    @Test
    void clearedRemovesOnlyItsModifiedEffect() {
        UUID entity = UUID.randomUUID();
        ResourceId speed = ResourceId.parse("minecraft:speed");
        ResourceId haste = ResourceId.parse("minecraft:haste");
        EffectClock clock = new EffectClock();
        EffectTimes listener = new EffectTimes(clock);
        listener.apply(Action.ADDED, false, entity, speed, 100L);
        listener.apply(Action.ADDED, false, entity, haste, 200L);

        // CraftBukkit emits one CLEARED event per old effect. If another effect's
        // event is cancelled, this MONITOR listener never sees that second event.
        listener.apply(Action.CLEARED, false, entity, speed, 300L);
        assertEquals(0L, clock.addTime(entity, speed));
        assertEquals(200L, clock.addTime(entity, haste));
        assertEquals(1, clock.trackedEntities());

        listener.apply(Action.CLEARED, false, entity, null, 400L);
        assertEquals(200L, clock.addTime(entity, haste));
    }

    @Test
    void onlyOverridingChangesResetTheUpdateClock() {
        UUID entity = UUID.randomUUID();
        ResourceId speed = ResourceId.parse("minecraft:speed");
        EffectClock clock = new EffectClock();
        EffectTimes listener = new EffectTimes(clock);
        listener.apply(Action.ADDED, false, entity, speed, 100L);
        listener.apply(Action.CHANGED, false, entity, speed, 150L);
        assertEquals(100L, clock.updateTime(entity, speed));

        listener.apply(Action.CHANGED, true, entity, speed, 175L);
        assertEquals(100L, clock.addTime(entity, speed));
        assertEquals(175L, clock.updateTime(entity, speed));
    }
}
