package com.darkspirit69.jadebridge.bukkit.era26_4;

import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.assertHex;
import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.mock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.Map;
import java.util.Optional;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;
import org.junit.jupiter.api.Test;

/** Jade e7e78d9: VAR_INT(-1 in love; positive animal/villager/allay countdown only). */
class MobBreedingProviderTest {
    @Test
    void emitsLoveSentinelAndPositiveAnimalCooldownButOmitsBabyOrReadyAnimal() {
        assertAnimal(true, 600, 0, "ff ff ff ff 0f");
        assertAnimal(false, 0, 300, "ac 02");
        for (int age : new int[] {-100, 0}) {
            Animals animal = animal(false, 0, age);
            assertTrue(MobBreedingProvider.INSTANCE.shouldRequestData(animal));
            assertEquals(Optional.empty(), MobBreedingProvider.INSTANCE.evaluate(animal));
        }
        assertEquals(ResourceId.parse("minecraft:mob_breeding"), MobBreedingProvider.INSTANCE.uid());
    }

    @Test
    void bindsConcreteVillagerButNeverAllAbstractVillagers() {
        Villager villager = mock(Villager.class, Map.of("getAge", 300));
        WanderingTrader trader = mock(WanderingTrader.class, Map.of("getAge", 300));
        assertTrue(MobBreedingProvider.INSTANCE.shouldRequestData(villager));
        assertHex("ac 02", MobBreedingProvider.INSTANCE.evaluate(villager));
        assertFalse(MobBreedingProvider.INSTANCE.shouldRequestData(trader));
        assertEquals(Optional.empty(), MobBreedingProvider.INSTANCE.evaluate(trader));
    }

    @Test
    void allayRequiresStrictlyPositiveCooldownBelowIntegerMaxValue() {
        assertAllay(300L, "ac 02");
        assertAllay(Integer.MAX_VALUE - 1L, "fe ff ff ff 07");
        for (long cooldown : new long[] {-1L, 0L, Integer.MAX_VALUE, Integer.MAX_VALUE + 1L}) {
            Allay allay = mock(Allay.class, Map.of("getDuplicationCooldown", cooldown));
            assertTrue(MobBreedingProvider.INSTANCE.shouldRequestData(allay));
            assertEquals(Optional.empty(), MobBreedingProvider.INSTANCE.evaluate(allay));
        }
    }

    @Test
    void inconsistentBukkitLoveStateFailsInsteadOfEmittingWrongSentinel() {
        assertThrows(IllegalStateException.class,
                () -> MobBreedingProvider.INSTANCE.evaluate(animal(true, 0, 0)));
        assertThrows(IllegalStateException.class,
                () -> MobBreedingProvider.INSTANCE.evaluate(animal(false, 10, 0)));
    }

    private static void assertAnimal(boolean love, int loveTicks, int age, String goldenHex) {
        Animals animal = animal(love, loveTicks, age);
        assertTrue(MobBreedingProvider.INSTANCE.shouldRequestData(animal));
        assertHex(goldenHex, MobBreedingProvider.INSTANCE.evaluate(animal));
    }

    private static Animals animal(boolean love, int loveTicks, int age) {
        return mock(Animals.class,
                Map.of("isLoveMode", love, "getLoveModeTicks", loveTicks, "getAge", age));
    }

    private static void assertAllay(long cooldown, String goldenHex) {
        Allay allay = mock(Allay.class, Map.of("getDuplicationCooldown", cooldown));
        assertTrue(MobBreedingProvider.INSTANCE.shouldRequestData(allay));
        assertHex(goldenHex, MobBreedingProvider.INSTANCE.evaluate(allay));
    }
}
