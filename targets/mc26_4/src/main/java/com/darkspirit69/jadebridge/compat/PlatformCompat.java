package com.darkspirit69.jadebridge.compat;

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
 * Minecraft 26.4 / Jade 26.4.x compatibility bridge:
 * {@code BlockHitResult.STREAM_CODEC}, {@code Holder}/{@code HolderSet} loot conditions,
 * {@code villager_restock} provider, and {@code COOLDOWN}-gated trial spawner cooldowns.
 */
public final class PlatformCompat {

    private static final Field POOL_CONDITION = field(LootPool.class, "condition");
    private static final Field ENTRY_CONDITION = field(LootPoolEntryContainer.class, "condition");
    private static final Field TERMS = field(AnyOfCondition.class.getSuperclass(), "terms");
    private static final Field NESTED_TABLES = field(NestedLootTable.class, "value");

    private PlatformCompat() {
    }

    public static String targetMinecraftVersion() {
        return "26.4";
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
        HolderSet<LootTable> tables = value(NESTED_TABLES, nested);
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
            HolderSet<LootItemCondition> terms = value(TERMS, condition);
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
        Optional<Holder<LootItemCondition>> condition = value(field, owner);
        return condition == null ? null
                : condition.map((@NonNull Holder<LootItemCondition> holder) -> holder.value()).orElse(null);
    }

    @Nullable
    @SuppressWarnings("unchecked")
    private static <T> T value(@Nullable Field field, Object owner) {
        if (field == null) {
            return null;
        }
        try {
            return (T) field.get(owner);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    @Nullable
    private static Field field(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
