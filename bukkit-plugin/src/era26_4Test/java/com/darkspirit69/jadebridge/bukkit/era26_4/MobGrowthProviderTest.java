package com.darkspirit69.jadebridge.bukkit.era26_4;

import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.assertHex;
import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.mock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Tadpole;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.Test;

/** Jade e7e78d9: positive VAR_INT(-age), or tadpole ticks-left, with explicit target gates. */
class MobGrowthProviderTest {
    @Test
    void emitsBabyAnimalAndAbstractVillagerGrowthLiterals() {
        assertAnimal(Animals.class, -1, "01");
        assertAnimal(Animals.class, -300, "ac 02");
        assertAnimal(AbstractVillager.class, -40, "28");
        assertAnimal(WanderingTrader.class, -100, "64");
    }

    @Test
    void adultsAgeLockedBabiesAndNonAllowListedBukkitAgeableDoNotApply() {
        Animals adult = animal(Animals.class, 100, true, false);
        Animals ageLocked = animal(Animals.class, -100, false, true);
        Zombie zombie = mock(Zombie.class,
                Map.of("getAge", -100, "isAdult", false, "getAgeLock", false));
        Ageable generic = mock(Ageable.class,
                Map.of("getAge", -100, "isAdult", false, "getAgeLock", false));
        for (var entity : new Ageable[] {adult, ageLocked, zombie, generic}) {
            assertFalse(MobGrowthProvider.INSTANCE.shouldRequestData(entity), entity.toString());
            assertEquals(Optional.empty(), MobGrowthProvider.INSTANCE.evaluate(entity));
        }
        assertEquals(ResourceId.parse("minecraft:mob_growth"), MobGrowthProvider.INSTANCE.uid());
    }

    @Test
    void tadpoleUsesTwentyFourThousandMinusAgeAndOmitsCompletedCountdown() {
        assertTadpole(0, "c0 bb 01");
        assertTadpole(23_980, "14");
        assertTadpole(-100, "a4 bc 01");
        for (int age : new int[] {24_000, 25_000}) {
            Tadpole tadpole = mock(Tadpole.class, Map.of("getAge", age));
            assertTrue(MobGrowthProvider.INSTANCE.shouldRequestData(tadpole));
            assertEquals(Optional.empty(), MobGrowthProvider.INSTANCE.evaluate(tadpole));
        }
        // Exact Bukkit 9d036ee5 pin has no Tadpole age-lock getter; hidden reflection is forbidden here.
        assertTrue(Arrays.stream(Tadpole.class.getMethods())
                .noneMatch(method -> method.getName().equals("getAgeLock")));
    }

    private static void assertAnimal(Class<? extends Ageable> type, int age, String goldenHex) {
        Ageable animal = animal(type, age, false, false);
        assertTrue(MobGrowthProvider.INSTANCE.shouldRequestData(animal));
        assertHex(goldenHex, MobGrowthProvider.INSTANCE.evaluate(animal));
    }

    private static <T extends Ageable> T animal(Class<T> type, int age, boolean adult, boolean locked) {
        return mock(type, Map.of("getAge", age, "isAdult", adult, "getAgeLock", locked));
    }

    private static void assertTadpole(int age, String goldenHex) {
        Tadpole tadpole = mock(Tadpole.class, Map.of("getAge", age));
        assertTrue(MobGrowthProvider.INSTANCE.shouldRequestData(tadpole));
        assertHex(goldenHex, MobGrowthProvider.INSTANCE.evaluate(tadpole));
    }
}
