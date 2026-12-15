package com.darkspirit69.jadebridge.bukkit.era26_4;

import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.assertHex;
import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.handler;
import static com.darkspirit69.jadebridge.bukkit.era26_4.EraProviderTestSupport.mock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.Map;
import java.util.Optional;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Creaking;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;

/** Jade e7e78d9 EntityHealthAndArmorProvider.java:32-45, 57-58; VanillaPlugin.java:151. */
class EntityHealthProviderTest {
    @Test
    void emitsPositiveAbsorptionAsBigEndianFloatLiterals() {
        assertAbsorption(0.5D, "3f 00 00 00");
        assertAbsorption(4.0D, "40 80 00 00");
        assertAbsorption(20.25D, "41 a2 00 00");
        assertEquals(ResourceId.parse("minecraft:entity_health"), EntityHealthProvider.INSTANCE.uid());
        assertEquals(-8000, EntityHealthProvider.INSTANCE.priority());
    }

    @Test
    void zeroAbsorptionOnVisibleEntityEmitsLiteralZeroFloat() {
        assertAbsorption(0.0D, "00 00 00 00");
        assertAbsorption(-0.0D, "00 00 00 00");
    }

    @Test
    void negativeAbsorptionUsesUpstreamZeroFallback() {
        assertAbsorption(-2.0D, "00 00 00 00");
    }

    @Test
    void armorStandsCreakingsAndNonLivingEntitiesAreExcludedWithoutAbsorptionReads() {
        ArmorStand stand = mock(ArmorStand.class, Map.of("getAbsorptionAmount", 4.0D));
        Creaking creaking = mock(Creaking.class, Map.of("getAbsorptionAmount", 4.0D));
        Entity entity = mock(Entity.class, Map.of());
        for (Entity excluded : new Entity[] {stand, creaking, entity}) {
            assertFalse(EntityHealthProvider.INSTANCE.shouldRequestData(excluded));
            assertEquals(Optional.empty(), EntityHealthProvider.INSTANCE.evaluate(excluded));
        }
        assertEquals(0, handler(stand).calls("getAbsorptionAmount"));
        assertEquals(0, handler(creaking).calls("getAbsorptionAmount"));
    }

    @Test
    void nonFiniteOrOverflowingAbsorptionFailsClosedOutsideTheBukkitValueContract() {
        for (double invalid : new double[] {Double.NaN, Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY, Float.MAX_VALUE * 2.0D}) {
            assertThrows(IllegalStateException.class,
                    () -> EntityHealthProvider.INSTANCE.evaluate(living(invalid)));
        }
    }

    private static void assertAbsorption(double absorption, String goldenHex) {
        LivingEntity living = living(absorption);
        assertTrue(EntityHealthProvider.INSTANCE.shouldRequestData(living));
        assertHex(goldenHex, EntityHealthProvider.INSTANCE.evaluate(living));
    }

    private static LivingEntity living(double absorption) {
        return mock(LivingEntity.class, Map.of("getAbsorptionAmount", absorption));
    }
}
