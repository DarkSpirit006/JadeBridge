package com.darkspirit69.jadebridge.compat;

import com.mojang.datafixers.util.Either;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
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
import org.jspecify.annotations.Nullable;

/**
 * Minecraft 26.1.2 / Jade 26.1.x compatibility bridge:
 * {@code FriendlyByteBuf} block-hit serialization, {@code advancements.criterion.ItemPredicate},
 * list-based loot conditions, and Jade 26.1's provider set (no villager breeding or restock,
 * trial spawner cooldown sent without {@code COOLDOWN} state gate).
 */
public final class PlatformCompat {

    private static final Field POOL_CONDITIONS = field(LootPool.class, "conditions");
    private static final Field ENTRY_CONDITIONS = field(LootPoolEntryContainer.class, "conditions");
    private static final Field TERMS = field(AnyOfCondition.class.getSuperclass(), "terms");
    private static final Field NESTED_CONTENTS = field(NestedLootTable.class, "contents");

    private PlatformCompat() {
    }

    public static String targetMinecraftVersion() {
        return "26.1.2";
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

    public static boolean matchesPoolCondition(LootPool pool, ItemStack tool) {
        List<LootItemCondition> conditions = value(POOL_CONDITIONS, pool);
        return conditions != null && isCorrectConditions(conditions, tool);
    }

    public static boolean matchesEntryCondition(LootPoolEntryContainer entry, ItemStack tool) {
        List<LootItemCondition> conditions = value(ENTRY_CONDITIONS, entry);
        return conditions != null && isCorrectConditions(conditions, tool);
    }

    public static List<LootTable> nestedLootTables(
            NestedLootTable nested,
            ReloadableServerRegistries.Holder lootRegistries) {
        Either<ResourceKey<LootTable>, LootTable> contents = value(NESTED_CONTENTS, nested);
        if (contents == null) {
            return List.of();
        }
        Optional<LootTable> resolved = contents.map(
                key -> lootRegistries.lookup().lookupOrThrow(Registries.LOOT_TABLE).get(key).map(Holder::value),
                Optional::of);
        return resolved.map(List::of).orElse(List.of());
    }

    private static boolean isCorrectConditions(List<LootItemCondition> conditions, ItemStack tool) {
        if (conditions.size() != 1) {
            return false;
        }
        LootItemCondition condition = conditions.getFirst();
        if (condition instanceof MatchTool matchTool) {
            ItemPredicate predicate = matchTool.predicate().orElse(null);
            return predicate != null && predicate.test(tool);
        }
        if (condition instanceof AnyOfCondition) {
            List<LootItemCondition> terms = value(TERMS, condition);
            if (terms != null) {
                for (LootItemCondition child : terms) {
                    if (isCorrectConditions(List.of(child), tool)) {
                        return true;
                    }
                }
            }
        }
        return false;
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
