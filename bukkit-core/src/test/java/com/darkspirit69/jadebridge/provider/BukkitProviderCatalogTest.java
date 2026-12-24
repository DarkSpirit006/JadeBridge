package com.darkspirit69.jadebridge.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.List;
import java.util.Optional;
import org.bukkit.block.Block;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Villager;
import org.junit.jupiter.api.Test;

class BukkitProviderCatalogTest {
    @Test
    void repeatedBindingsShareWireIdsAndRetainExplicitTargetOrder() {
        TestEntityProvider growth = new TestEntityProvider(ResourceId.parse("minecraft:mob_growth"), 0);
        TestEntityProvider health = new TestEntityProvider(ResourceId.parse("minecraft:entity_health"), -8000);
        BukkitProviderCatalog catalog = BukkitProviderCatalog.builder("jade-test", "test")
                .registerEntity(growth, Animals.class)
                .registerEntity(growth, Villager.class)
                .registerEntity(growth, Animals.class)
                .registerEntity(health, LivingEntity.class)
                .build();

        assertEquals(List.of(ResourceId.parse("minecraft:mob_growth"), ResourceId.parse("minecraft:entity_health")),
                catalog.entityManifest().uids());
        assertEquals(0, catalog.entities().get(0).manifestEntry().wireId());
        assertEquals(0, catalog.entities().get(0).manifestEntry().registrationOrdinal());
        assertEquals(1, catalog.entities().get(1).manifestEntry().wireId());
        assertEquals(3, catalog.entities().get(1).manifestEntry().registrationOrdinal());
        assertEquals(List.of(Animals.class, Villager.class), catalog.entities().get(0).targetTypes());
        assertEquals(-8000, catalog.entity(1).provider().priority());
        assertNull(catalog.entity(2));
    }

    @Test
    void rejectsCrossInstanceDuplicateUidsAndWrongTargetLanes() {
        ResourceId duplicate = ResourceId.parse("minecraft:duplicate");
        BukkitProviderCatalog.Builder entities = BukkitProviderCatalog.builder("contract", "era")
                .registerEntity(new TestEntityProvider(duplicate, 0), Animals.class);
        assertThrows(IllegalArgumentException.class,
                () -> entities.registerEntity(new TestEntityProvider(duplicate, 0), LivingEntity.class));
        assertThrows(IllegalArgumentException.class,
                () -> entities.registerEntity(new TestEntityProvider(ResourceId.parse("minecraft:x"), 0), Block.class));
        assertThrows(IllegalArgumentException.class,
                () -> BukkitProviderCatalog.builder("contract", " ").build());
    }

    private record TestEntityProvider(ResourceId uid, int priority) implements BukkitEntityProvider {
        @Override
        public boolean shouldRequestData(Entity entity) {
            return false;
        }

        @Override
        public Optional<byte[]> streamData(Entity entity) {
            return Optional.empty();
        }
    }
}
