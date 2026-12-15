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
import org.bukkit.block.BrewingStand;
import org.bukkit.block.Chest;
import org.junit.jupiter.api.Test;

/** Jade e7e78d9: BrewingStandProvider.Data = (VAR_INT fuel, VAR_INT time). */
class BrewingStandProviderTest {
    @Test
    void emitsLiteralVarIntPairsForIdleAndActiveBrewingAndSharesOneSnapshot() {
        assertTarget(0, 0, "00 00");
        assertTarget(20, 400, "14 90 03");
        assertTarget(300, 20, "ac 02 14");
    }

    @Test
    void rejectsNonBrewingStateWithoutReadingValuesAndPinsIdentity() {
        Chest chest = mock(Chest.class, Map.of());
        Block block = mock(Block.class, Map.of("getState", chest));
        BlockTarget target = new BlockTarget(block);
        assertFalse(BrewingStandProvider.INSTANCE.shouldRequestData(target));
        assertEquals(Optional.empty(), BrewingStandProvider.INSTANCE.evaluate(target));
        assertEquals(0, handler(chest).calls("getFuelLevel"));
        assertEquals(1, handler(block).calls("getState"));
        assertEquals(ResourceId.parse("minecraft:brewing_stand"), BrewingStandProvider.INSTANCE.uid());
        assertEquals(0, BrewingStandProvider.INSTANCE.priority());
    }

    private static void assertTarget(int fuel, int time, String goldenHex) {
        BrewingStand stand = mock(BrewingStand.class,
                Map.of("getFuelLevel", fuel, "getBrewingTime", time));
        Block block = mock(Block.class, Map.of("getState", stand));
        BlockTarget target = new BlockTarget(block);
        assertTrue(BrewingStandProvider.INSTANCE.shouldRequestData(target));
        assertHex(goldenHex, BrewingStandProvider.INSTANCE.streamData(target));
        assertEquals(1, handler(block).calls("getState"));
        assertEquals(1, handler(stand).calls("getFuelLevel"));
        assertEquals(1, handler(stand).calls("getBrewingTime"));
    }
}
