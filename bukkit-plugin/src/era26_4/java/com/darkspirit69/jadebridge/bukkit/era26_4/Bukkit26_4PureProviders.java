package com.darkspirit69.jadebridge.bukkit.era26_4;

import com.darkspirit69.jadebridge.provider.BukkitProviderCatalog;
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

/**
 * Partial B2a catalog pinned to Jade {@code e7e78d9fb2f03c3cef484747451de997d550102c}.
 * Registration order follows VanillaPlugin lines 124-151 and includes implemented rows only.
 * Constructing this catalog does not select an adapter or register any Jade channel.
 */
public final class Bukkit26_4PureProviders {
    public static final String JADE_SOURCE_COMMIT = "e7e78d9fb2f03c3cef484747451de997d550102c";
    public static final String JADE_CONTRACT = "jade-26.4.0-" + JADE_SOURCE_COMMIT;
    public static final String WIRE_ERA = "jade-stream-" + JADE_SOURCE_COMMIT;

    private Bukkit26_4PureProviders() {
    }

    public static BukkitProviderCatalog createCatalog() {
        return BukkitProviderCatalog.builder(JADE_CONTRACT, WIRE_ERA)
                .registerBlock(BrewingStandProvider.INSTANCE, BrewingStand.class)
                .registerBlock(BeehiveProvider.INSTANCE, Beehive.class)
                .registerBlock(HopperLockProvider.INSTANCE, Hopper.class)
                .registerEntity(MobGrowthProvider.INSTANCE, Animals.class)
                .registerEntity(MobGrowthProvider.INSTANCE, AbstractVillager.class)
                .registerEntity(MobGrowthProvider.INSTANCE, Tadpole.class)
                .registerEntity(MobBreedingProvider.INSTANCE, Animals.class)
                .registerEntity(MobBreedingProvider.INSTANCE, Villager.class)
                .registerEntity(MobBreedingProvider.INSTANCE, Allay.class)
                .registerEntity(ZombieVillagerProvider.INSTANCE, ZombieVillager.class)
                .registerEntity(WaxedProvider.INSTANCE, CopperGolem.class)
                .registerEntity(EntityHealthProvider.INSTANCE, LivingEntity.class)
                .build();
    }
}
