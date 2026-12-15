package com.darkspirit69.jadebridge.bukkit.era26_4;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.provider.BukkitProviderCatalog;
import com.darkspirit69.jadebridge.provider.ProviderManifest;
import java.util.List;
import org.bukkit.block.Beehive;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.data.type.Hopper;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Animals;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Tadpole;
import org.bukkit.entity.Villager;
import org.bukkit.entity.ZombieVillager;
import org.junit.jupiter.api.Test;

class Bukkit26_4PureProvidersManifestTest {
    @Test
    void blockManifestContainsOnlyImplementedRowsInUpstreamOrder() {
        BukkitProviderCatalog catalog = Bukkit26_4PureProviders.createCatalog();
        ProviderManifest manifest = catalog.blockManifest();
        assertEquals(Bukkit26_4PureProviders.JADE_CONTRACT, manifest.jadeContract());
        assertEquals(uids("brewing_stand", "beehive", "hopper_lock"), manifest.uids());
        assertEntry(manifest, 0, 0, 0);
        assertEntry(manifest, 1, 1, 0);
        assertEntry(manifest, 2, 2, -10090);
        assertEquals(List.of(BrewingStand.class), catalog.blocks().get(0).targetTypes());
        assertEquals(List.of(Beehive.class), catalog.blocks().get(1).targetTypes());
        assertEquals(List.of(Hopper.class), catalog.blocks().get(2).targetTypes());
    }

    @Test
    void entityManifestDeduplicatesExplicitGrowthAndBreedingBindings() {
        BukkitProviderCatalog catalog = Bukkit26_4PureProviders.createCatalog();
        ProviderManifest manifest = catalog.entityManifest();
        assertEquals(uids("mob_growth", "mob_breeding", "zombie_villager", "waxed", "entity_health"),
                manifest.uids());
        assertEntry(manifest, 0, 0, 0);
        assertEntry(manifest, 1, 3, 0);
        assertEntry(manifest, 2, 6, 0);
        assertEntry(manifest, 3, 7, -10090);
        assertEntry(manifest, 4, 8, -8000);
        assertEquals(List.of(Animals.class, AbstractVillager.class, Tadpole.class),
                catalog.entity(0).targetTypes());
        assertEquals(List.of(Animals.class, Villager.class, Allay.class), catalog.entity(1).targetTypes());
        assertEquals(List.of(ZombieVillager.class), catalog.entity(2).targetTypes());
        assertEquals(List.of(CopperGolem.class), catalog.entity(3).targetTypes());
        assertEquals(List.of(LivingEntity.class), catalog.entity(4).targetTypes());
        assertSame(MobGrowthProvider.INSTANCE, catalog.entity(0).provider());
        assertSame(MobBreedingProvider.INSTANCE, catalog.entity(1).provider());
        manifest.entries().forEach(entry -> assertEquals(Bukkit26_4PureProviders.WIRE_ERA, entry.wireEra()));
    }

    private static List<ResourceId> uids(String... paths) {
        return java.util.Arrays.stream(paths).map(ResourceId::withDefaultNamespace).toList();
    }

    private static void assertEntry(ProviderManifest manifest, int wireId, int ordinal, int priority) {
        ProviderManifest.Entry entry = manifest.entry(wireId).orElseThrow();
        assertEquals(wireId, entry.wireId());
        assertEquals(ordinal, entry.registrationOrdinal());
        assertEquals(priority, entry.priority());
    }
}
