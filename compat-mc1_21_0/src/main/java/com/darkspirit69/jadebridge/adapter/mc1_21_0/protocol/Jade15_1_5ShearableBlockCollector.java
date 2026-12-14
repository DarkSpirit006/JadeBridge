package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import com.mojang.datafixers.util.Either;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.world.level.storage.loot.predicates.AnyOfCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.MatchTool;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.AlternativesEntry;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;

/**
 * Mirrors Jade 15.1.5 LootTableMineableCollector at
 * ea835b1e6c43a041966af897d98ae202a39eee42. Tables are read from the live server registry
 * (so datapack overrides are honored); recursive tables are bounded against cyclic input.
 */
public final class Jade15_1_5ShearableBlockCollector {
    private static final int MAX_NESTED_TABLE_DEPTH = 32;

    private Jade15_1_5ShearableBlockCollector() {
    }

    public static List<Block> collect(RegistryAccess registryAccess) {
        Registry<LootTable> lootTables = registryAccess.registryOrThrow(Registries.LOOT_TABLE);
        ItemStack shears = Items.SHEARS.getDefaultInstance();
        List<Block> result = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (isShearableWithoutLootTable(block.defaultBlockState(), shears)) {
                continue;
            }
            LootTable lootTable = lootTables.get(block.getLootTable());
            if (matches(lootTable, lootTables, shears, 0,
                    Collections.newSetFromMap(new IdentityHashMap<>()))) {
                result.add(block);
            }
        }
        return List.copyOf(result);
    }

    static boolean isShearableWithoutLootTable(BlockState state, ItemStack shears) {
        if (state.is(net.minecraft.world.level.block.Blocks.TRIPWIRE)) {
            return true;
        }
        if (shears.isCorrectToolForDrops(state)) {
            return true;
        }
        Tool tool = shears.get(DataComponents.TOOL);
        return tool != null && tool.getMiningSpeed(state) > tool.defaultMiningSpeed();
    }

    private static boolean matches(LootTable table, Registry<LootTable> registry, ItemStack tool,
                                   int depth, Set<LootTable> active) {
        if (table == null || table == LootTable.EMPTY || depth > MAX_NESTED_TABLE_DEPTH || !active.add(table)) {
            return false;
        }
        try {
            for (LootPool pool : table.pools) {
                for (LootPoolEntryContainer entry : pool.entries) {
                    if (matches(entry, registry, tool, depth, active)) {
                        return true;
                    }
                }
            }
            return false;
        } finally {
            active.remove(table);
        }
    }

    private static boolean matches(LootPoolEntryContainer entry, Registry<LootTable> registry,
                                   ItemStack tool, int depth, Set<LootTable> active) {
        if (entry instanceof AlternativesEntry alternatives) {
            for (LootPoolEntryContainer child : alternatives.children) {
                if (matches(child, registry, tool, depth, active)) {
                    return true;
                }
            }
            return false;
        }
        if (entry instanceof NestedLootTable nested) {
            Either<ResourceKey<LootTable>, LootTable> contents = nested.contents;
            LootTable child = contents.map(registry::get, Function.identity());
            return matches(child, registry, tool, depth + 1, active);
        }
        return isCorrectConditions(entry.conditions, tool);
    }

    static boolean isCorrectConditions(List<LootItemCondition> conditions, ItemStack tool) {
        if (conditions.size() != 1) {
            return false;
        }
        LootItemCondition condition = conditions.getFirst();
        if (condition instanceof MatchTool matchTool) {
            var predicate = matchTool.predicate().orElse(null);
            return predicate != null && predicate.test(tool);
        }
        if (condition instanceof AnyOfCondition anyOf) {
            for (LootItemCondition child : anyOf.terms) {
                if (isCorrectConditions(List.of(child), tool)) {
                    return true;
                }
            }
        }
        return isShearsDigAbility(condition);
    }

    /** Jade 15.1.5 uses its mixin accessor for this 1.21 condition; avoid a hard Jade dependency. */
    private static boolean isShearsDigAbility(LootItemCondition condition) {
        try {
            Method getter = condition.getClass().getMethod("getAbility");
            Object ability = getter.invoke(condition);
            return ability instanceof Enum<?> enumValue && "SHEARS_DIG".equals(enumValue.name());
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }
}
