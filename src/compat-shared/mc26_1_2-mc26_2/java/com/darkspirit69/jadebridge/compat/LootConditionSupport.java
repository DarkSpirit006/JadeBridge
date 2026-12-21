package com.darkspirit69.jadebridge.compat;

import com.darkspirit69.jadebridge.util.ReflectiveFields;
import com.mojang.datafixers.util.Either;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.predicates.AnyOfCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * Shared loot-condition internals compiled by both the 26.1.2 and 26.2 targets from
 * {@code src/compat-shared/mc26_1_2-mc26_2}: reflection handles, the entry-condition
 * matcher (the per-target {@code ItemPredicate} package differs, so the MatchTool test
 * is supplied by the caller), and nested-table resolution.
 */
public final class LootConditionSupport {
    private static final Field ENTRY_CONDITIONS = ReflectiveFields.field(LootPoolEntryContainer.class, "conditions");
    private static final Field TERMS = ReflectiveFields.field(AnyOfCondition.class.getSuperclass(), "terms");
    private static final Field NESTED_CONTENTS = ReflectiveFields.field(NestedLootTable.class, "contents");

    private LootConditionSupport() {
    }

    public static List<LootItemCondition> entryConditions(LootPoolEntryContainer entry) {
        return ReflectiveFields.value(ENTRY_CONDITIONS, entry);
    }

    public static boolean isCorrectConditions(List<LootItemCondition> conditions, ItemStack tool,
                                              Predicate<LootItemCondition> matchToolMatcher) {
        if (conditions.size() != 1) {
            return false;
        }
        LootItemCondition condition = conditions.getFirst();
        if (matchToolMatcher.test(condition)) {
            return true;
        }
        if (condition instanceof AnyOfCondition) {
            List<LootItemCondition> terms = ReflectiveFields.value(TERMS, condition);
            if (terms != null) {
                for (LootItemCondition child : terms) {
                    if (isCorrectConditions(List.of(child), tool, matchToolMatcher)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static List<LootTable> nestedLootTables(
            NestedLootTable nested,
            ReloadableServerRegistries.Holder lootRegistries) {
        Either<ResourceKey<LootTable>, LootTable> contents = ReflectiveFields.value(NESTED_CONTENTS, nested);
        if (contents == null) {
            return List.of();
        }
        Optional<LootTable> resolved = contents.map(
                key -> lootRegistries.lookup().lookupOrThrow(Registries.LOOT_TABLE).get(key).map(Holder::value),
                Optional::of);
        return resolved.map(List::of).orElse(List.of());
    }
}
