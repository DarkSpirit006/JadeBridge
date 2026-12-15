package com.darkspirit69.jadebridge.bukkit.era26_4;

import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.assertHex;
import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.handler;
import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.mock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.Map;
import java.util.Optional;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.ZombieVillager;
import org.junit.jupiter.api.Test;

/** Jade e7e78d9: conversion-gated positive VAR_INT villagerConversionTime. */
class ZombieVillagerProviderTest {
    @Test
    void emitsPositiveConversionCountdownsOnly() {
        assertConversion(1, "01");
        assertConversion(400, "90 03");
        ZombieVillager zero = zombie(true, 0);
        assertTrue(ZombieVillagerProvider.INSTANCE.shouldRequestData(zero));
        assertEquals(Optional.empty(), ZombieVillagerProvider.INSTANCE.evaluate(zero));
        assertEquals(ResourceId.parse("minecraft:zombie_villager"), ZombieVillagerProvider.INSTANCE.uid());
    }

    @Test
    void nonConvertingAndOrdinaryZombiesNeverCallThrowingConversionGetter() {
        ZombieVillager idle = mock(ZombieVillager.class, Map.of(
                "isConverting", false,
                "getConversionTime", (EraProviderTestSupport.ThrowingSupplier<Object>) () -> {
                    throw new AssertionError("getConversionTime called while not converting");
                }));
        Zombie ordinary = mock(Zombie.class, Map.of());
        assertFalse(ZombieVillagerProvider.INSTANCE.shouldRequestData(idle));
        assertEquals(Optional.empty(), ZombieVillagerProvider.INSTANCE.evaluate(idle));
        assertEquals(Optional.empty(), ZombieVillagerProvider.INSTANCE.streamData(idle));
        assertEquals(0, handler(idle).calls("getConversionTime"));
        assertFalse(ZombieVillagerProvider.INSTANCE.shouldRequestData(ordinary));
        assertEquals(Optional.empty(), ZombieVillagerProvider.INSTANCE.evaluate(ordinary));
    }

    private static void assertConversion(int time, String goldenHex) {
        ZombieVillager zombie = zombie(true, time);
        assertTrue(ZombieVillagerProvider.INSTANCE.shouldRequestData(zombie));
        assertHex(goldenHex, ZombieVillagerProvider.INSTANCE.evaluate(zombie));
    }

    private static ZombieVillager zombie(boolean converting, int time) {
        return mock(ZombieVillager.class, Map.of("isConverting", converting, "getConversionTime", time));
    }
}
