package com.darkspirit69.jadebridge.bukkit.era26_4;

import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.mock;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.Map;
import java.util.Optional;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;

/** Explicit B2-prep mandate: -1L emits Unit; pinned Jade -2L conflict remains unqualified. */
class WaxedProviderTest {
    @Test
    void requestedMinusOneSentinelEmitsExactlyZeroLengthUnit() {
        CopperGolem golem = golem(-1L);
        assertTrue(WaxedProvider.INSTANCE.shouldRequestData(golem));
        Optional<byte[]> encoded = WaxedProvider.INSTANCE.evaluate(golem);
        assertTrue(encoded.isPresent());
        assertArrayEquals(new byte[0], encoded.get());
        assertEquals(ResourceId.parse("minecraft:waxed"), WaxedProvider.INSTANCE.uid());
        assertEquals(-10090, WaxedProvider.INSTANCE.priority());
        assertEquals(-1L, WaxedProvider.REQUESTED_WAXED_TICK);
        assertEquals(-2L, WaxedProvider.PINNED_JADE_WAXED_TICK);
    }

    @Test
    void pinnedJadeMinusTwoUnsetZeroAndFutureTicksDoNotEmitUnderMandatedRule() {
        for (long tick : new long[] {-2L, 0L, 1L, 100_000L}) {
            CopperGolem golem = golem(tick);
            assertTrue(WaxedProvider.INSTANCE.shouldRequestData(golem));
            assertEquals(Optional.empty(), WaxedProvider.INSTANCE.evaluate(golem));
        }
        LivingEntity other = mock(LivingEntity.class, Map.of());
        assertFalse(WaxedProvider.INSTANCE.shouldRequestData(other));
        assertEquals(Optional.empty(), WaxedProvider.INSTANCE.evaluate(other));
    }

    private static CopperGolem golem(long tick) {
        return mock(CopperGolem.class, Map.of("getNextWeatheringTick", tick));
    }
}
