package com.darkspirit69.jadebridge.bukkit.era26_4;

import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.assertHex;
import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.handler;
import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.mock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.provider.BlockTarget;
import java.util.Map;
import java.util.Optional;
import org.bukkit.block.Beehive;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.junit.jupiter.api.Test;

/** Jade e7e78d9: BeehiveProvider = BYTE(full ? occupantCount : -occupantCount). */
class BeehiveProviderTest {
    @Test
    void emitsEmptyNonFullFullAndConfigurableCapacityGoldenBytes() {
        assertHive(0, 3, false, "00");
        assertHive(2, 3, false, "fe");
        assertHive(3, 3, true, "03");
        assertHive(4, 5, false, "fc");
        assertHive(5, 5, true, "05");
        assertHive(1, 1, true, "01");
    }

    @Test
    void rejectsWrongStateAndInvalidOrUnrepresentableStorageSnapshots() {
        Chest chest = mock(Chest.class, Map.of());
        BlockTarget nonHive = new BlockTarget(mock(Block.class, Map.of("getState", chest)));
        assertFalse(BeehiveProvider.INSTANCE.shouldRequestData(nonHive));
        assertEquals(Optional.empty(), BeehiveProvider.INSTANCE.evaluate(nonHive));

        assertInvalid(-1, 3, false);
        assertInvalid(4, 3, false);
        assertInvalid(2, 3, true);
        assertInvalid(128, 128, true);
        assertEquals(ResourceId.parse("minecraft:beehive"), BeehiveProvider.INSTANCE.uid());
    }

    private static void assertInvalid(int count, int maximum, boolean full) {
        Beehive hive = mock(Beehive.class, Map.of(
                "getEntityCount", count, "getMaxEntities", maximum, "isFull", full));
        BlockTarget target = new BlockTarget(mock(Block.class, Map.of("getState", hive)));
        assertThrows(IllegalStateException.class, () -> BeehiveProvider.INSTANCE.evaluate(target));
    }

    private static void assertHive(int count, int maximum, boolean full, String goldenHex) {
        Beehive hive = mock(Beehive.class, Map.of(
                "getEntityCount", count, "getMaxEntities", maximum, "isFull", full));
        Block block = mock(Block.class, Map.of("getState", hive));
        BlockTarget target = new BlockTarget(block);
        assertTrue(BeehiveProvider.INSTANCE.shouldRequestData(target));
        assertHex(goldenHex, BeehiveProvider.INSTANCE.evaluate(target));
        assertEquals(1, handler(block).calls("getState"));
        assertEquals(1, handler(hive).calls("getEntityCount"));
        assertEquals(1, handler(hive).calls("getMaxEntities"));
        assertEquals(1, handler(hive).calls("isFull"));
    }
}
