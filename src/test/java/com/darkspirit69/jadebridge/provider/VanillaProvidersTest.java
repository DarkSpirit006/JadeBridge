package com.darkspirit69.jadebridge.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.TestEnv;
import com.darkspirit69.jadebridge.compat.PlatformCompat;
import com.darkspirit69.jadebridge.provider.entity.MobBreedingProvider;
import com.darkspirit69.jadebridge.provider.entity.VillagerRestockProvider;
import net.minecraft.world.entity.npc.villager.Villager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class VanillaProvidersTest {

    @BeforeAll
    static void boot() {
        TestEnv.boot();
    }

    @Test
    void providerRegistrationsMatchTargetJadeCapabilities() {
        ProviderRegistry registry = VanillaProviders.create();

        assertEquals(13, registry.blockProviderCount());
        assertEquals(13, registry.blockProviderIds().size());

        boolean hasRestock = PlatformCompat.supportsVillagerRestock();
        assertEquals(hasRestock ? 12 : 11, registry.entityProviderCount());
        assertEquals(hasRestock, registry.entityProviderIds().contains(VillagerRestockProvider.ID));

        var villagerProviders = registry.providersFor(Villager.class);
        assertEquals(PlatformCompat.supportsVillagerBreeding(), villagerProviders.contains(MobBreedingProvider.INSTANCE));
        assertEquals(hasRestock, villagerProviders.contains(VillagerRestockProvider.INSTANCE));
        assertTrue(registry.entityProviderIds().contains(MobBreedingProvider.ID));
        assertFalse(registry.blockProviderIds().isEmpty());
    }
}
