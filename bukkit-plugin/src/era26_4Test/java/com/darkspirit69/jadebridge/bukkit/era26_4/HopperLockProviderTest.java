package com.darkspirit69.jadebridge.bukkit.era26_4;

import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.assertHex;
import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.handler;
import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.mock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.provider.BlockTarget;
import java.util.Map;
import java.util.Optional;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Hopper;
import org.junit.jupiter.api.Test;

/** Jade e7e78d9: HopperLockProvider = BOOL(!ENABLED), required client provider. */
class HopperLockProviderTest {
    @Test
    void emitsUnlockedAndLockedBooleanLiteralsWithoutBlockStateSnapshot() {
        assertHopper(true, "00");
        assertHopper(false, "01");
    }

    @Test
    void rejectsNonHopperBlockDataAndPinsUidAndObjectNameRelativePriority() {
        BlockData other = mock(BlockData.class, Map.of());
        BlockTarget target = new BlockTarget(mock(Block.class, Map.of("getBlockData", other)));
        assertFalse(HopperLockProvider.INSTANCE.shouldRequestData(target));
        assertEquals(Optional.empty(), HopperLockProvider.INSTANCE.evaluate(target));
        assertEquals(ResourceId.parse("minecraft:hopper_lock"), HopperLockProvider.INSTANCE.uid());
        assertEquals(-10090, HopperLockProvider.INSTANCE.priority());
    }

    private static void assertHopper(boolean enabled, String goldenHex) {
        Hopper hopper = mock(Hopper.class, Map.of("isEnabled", enabled));
        Block block = mock(Block.class, Map.of("getBlockData", hopper));
        BlockTarget target = new BlockTarget(block);
        assertTrue(HopperLockProvider.INSTANCE.shouldRequestData(target));
        assertHex(goldenHex, HopperLockProvider.INSTANCE.evaluate(target));
        assertEquals(1, handler(block).calls("getBlockData"));
        assertEquals(0, handler(block).calls("getState"));
        assertEquals(1, handler(hopper).calls("isEnabled"));
    }
}
