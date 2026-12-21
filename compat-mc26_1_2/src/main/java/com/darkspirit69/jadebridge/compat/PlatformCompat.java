package com.darkspirit69.jadebridge.compat;

import com.darkspirit69.jadebridge.util.ReflectiveFields;
import java.lang.reflect.Field;
import java.util.List;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.MatchTool;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Minecraft 26.1.2 / Jade 26.1.x compatibility bridge:
 * {@code FriendlyByteBuf} block-hit serialization, {@code advancements.criterion.ItemPredicate},
 * list-based loot conditions, and Jade 26.1's provider set (no villager breeding or restock,
 * trial spawner cooldown sent without {@code COOLDOWN} state gate).
 */
public final class PlatformCompat {
    private static final Field POOL_CONDITIONS = ReflectiveFields.field(LootPool.class, "conditions");

    private PlatformCompat() {
    }

    public static String targetMinecraftVersion() {
        return "26.1.2";
    }

    /** Exact accepted versions for this target: explicit strings, never ranges or prefixes. */
    public static java.util.Set<String> targetMinecraftVersions() {
        return java.util.Set.of("26.1.2");
    }

    public static BlockHitResult readBlockHitResult(FriendlyByteBuf buf) {
        return buf.readBlockHitResult();
    }

    public static void writeBlockHitResult(FriendlyByteBuf buf, BlockHitResult hit) {
        buf.writeBlockHitResult(hit);
    }

    public static boolean supportsVillagerBreeding() {
        return false;
    }

    public static boolean supportsVillagerRestock() {
        return false;
    }

    public static boolean requiresTrialSpawnerCooldownState() {
        return false;
    }

    public static List<LootTable> nestedLootTables(
            NestedLootTable nested,
            ReloadableServerRegistries.Holder lootRegistries) {
        return LootConditionSupport.nestedLootTables(nested, lootRegistries);
    }

    public static boolean matchesPoolCondition(LootPool pool, ItemStack tool) {
        List<LootItemCondition> conditions = ReflectiveFields.value(POOL_CONDITIONS, pool);
        return conditions != null
                && LootConditionSupport.isCorrectConditions(conditions, tool,
                        condition -> matchToolCondition(condition, tool));
    }

    public static boolean matchesEntryCondition(LootPoolEntryContainer entry, ItemStack tool) {
        List<LootItemCondition> conditions = LootConditionSupport.entryConditions(entry);
        return conditions != null
                && LootConditionSupport.isCorrectConditions(conditions, tool,
                        condition -> matchToolCondition(condition, tool));
    }

    private static boolean matchToolCondition(LootItemCondition condition, ItemStack tool) {
        if (condition instanceof MatchTool matchTool) {
            ItemPredicate predicate = matchTool.predicate().orElse(null);
            return predicate != null && predicate.test(tool);
        }
        return false;
    }
}
