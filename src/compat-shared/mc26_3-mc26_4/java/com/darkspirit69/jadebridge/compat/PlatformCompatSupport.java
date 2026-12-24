package com.darkspirit69.jadebridge.compat;

import com.darkspirit69.jadebridge.util.ReflectiveFields;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.predicates.AnyOfCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.MatchTool;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Shared Minecraft 26.3+ compatibility helpers compiled once per target from the
 * {@code src/compat-shared/mc26_3-mc26_4} source tree: block-hit serialization,
 * loot-condition matching, and capability flags used by both 26.3 and 26.4.
 */
public class PlatformCompatSupport {

    private static final Field POOL_CONDITION = ReflectiveFields.field(LootPool.class, "condition");
    private static final Field ENTRY_CONDITION = ReflectiveFields.field(LootPoolEntryContainer.class, "condition");
    private static final Field TERMS = ReflectiveFields.field(AnyOfCondition.class.getSuperclass(), "terms");
    private static final Field NESTED_TABLES = ReflectiveFields.field(NestedLootTable.class, "value");

    PlatformCompatSupport() {
    }

    public static BlockHitResult readBlockHitResult(FriendlyByteBuf buf) {
        return BlockHitResult.STREAM_CODEC.decode(buf);
    }

    public static void writeBlockHitResult(FriendlyByteBuf buf, BlockHitResult hit) {
        BlockHitResult.STREAM_CODEC.encode(buf, hit);
    }

    public static boolean supportsVillagerBreeding() {
        return true;
    }

    public static boolean supportsVillagerRestock() {
        return true;
    }

    public static boolean requiresTrialSpawnerCooldownState() {
        return true;
    }

    public static boolean matchesPoolCondition(LootPool pool, ItemStack tool) {
        LootItemCondition condition = conditionOf(POOL_CONDITION, pool);
        return condition != null && isCorrectConditions(condition, tool);
    }

    public static boolean matchesEntryCondition(LootPoolEntryContainer entry, ItemStack tool) {
        LootItemCondition condition = conditionOf(ENTRY_CONDITION, entry);
        return condition != null && isCorrectConditions(condition, tool);
    }

    public static List<LootTable> nestedLootTables(
            NestedLootTable nested,
            ReloadableServerRegistries.Holder lootRegistries) {
        HolderSet<LootTable> tables = ReflectiveFields.value(NESTED_TABLES, nested);
        if (tables == null) {
            return List.of();
        }
        List<LootTable> result = new ArrayList<>();
        for (Holder<LootTable> table : tables) {
            result.add(table.value());
        }
        return result;
    }

    private static boolean isCorrectConditions(LootItemCondition condition, ItemStack tool) {
        if (condition instanceof MatchTool matchTool) {
            ItemPredicate predicate = matchTool.predicate().orElse(null);
            return predicate != null && predicate.test(tool);
        }
        if (condition instanceof AnyOfCondition) {
            HolderSet<LootItemCondition> terms = ReflectiveFields.value(TERMS, condition);
            if (terms != null) {
                for (Holder<LootItemCondition> child : terms) {
                    if (isCorrectConditions(child.value(), tool)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Nullable
    private static LootItemCondition conditionOf(@Nullable Field field, Object owner) {
        Optional<Holder<LootItemCondition>> condition = ReflectiveFields.value(field, owner);
        return condition == null ? null
                : condition.map((@NonNull Holder<LootItemCondition> holder) -> holder.value()).orElse(null);
    }

}
