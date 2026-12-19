package com.darkspirit69.jadebridge.compat;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Minecraft 26.3 / Jade 26.3.x compatibility bridge:
 * {@code BlockHitResult.STREAM_CODEC}, {@code Holder}/{@code HolderSet} loot conditions,
 * {@code villager_restock} provider, and {@code COOLDOWN}-gated trial spawner cooldowns.
 * Version-identical helpers live in {@link PlatformCompatSupport} (one shared source
 * tree compiled by the 26.3 and 26.4 targets against their own server APIs); this
 * facade keeps the per-target API surface.
 */
public final class PlatformCompat {

    private PlatformCompat() {
    }

    public static String targetMinecraftVersion() {
        return "26.3";
    }

    public static BlockHitResult readBlockHitResult(FriendlyByteBuf buf) {
        return PlatformCompatSupport.readBlockHitResult(buf);
    }

    public static void writeBlockHitResult(FriendlyByteBuf buf, BlockHitResult hit) {
        PlatformCompatSupport.writeBlockHitResult(buf, hit);
    }

    public static boolean supportsVillagerBreeding() {
        return PlatformCompatSupport.supportsVillagerBreeding();
    }

    public static boolean supportsVillagerRestock() {
        return PlatformCompatSupport.supportsVillagerRestock();
    }

    public static boolean requiresTrialSpawnerCooldownState() {
        return PlatformCompatSupport.requiresTrialSpawnerCooldownState();
    }

    public static boolean matchesPoolCondition(LootPool pool, ItemStack tool) {
        return PlatformCompatSupport.matchesPoolCondition(pool, tool);
    }

    public static boolean matchesEntryCondition(LootPoolEntryContainer entry, ItemStack tool) {
        return PlatformCompatSupport.matchesEntryCondition(entry, tool);
    }

    public static List<LootTable> nestedLootTables(
            NestedLootTable nested,
            ReloadableServerRegistries.Holder lootRegistries) {
        return PlatformCompatSupport.nestedLootTables(nested, lootRegistries);
    }
}
