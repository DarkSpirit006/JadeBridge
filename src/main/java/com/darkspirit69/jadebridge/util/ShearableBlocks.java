package com.darkspirit69.jadebridge.util;

import com.darkspirit69.jadebridge.compat.PlatformCompat;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.AlternativesEntry;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import org.jspecify.annotations.Nullable;

/**
 * Collects every block whose loot table drops something when broken with shears,
 * the list Jade's {@code LootTableMineableCollector} builds for the harvest tool
 * feature. Runs once per server load and after datapack reloads; version-specific
 * loot condition and nested-table internals delegate to {@link PlatformCompat}.
 */
public final class ShearableBlocks {

    private static volatile List<Block> blocks = List.of();

    private static final Field POOLS = field(LootTable.class, "pools");
    private static final Field ENTRIES = field(LootPool.class, "entries");
    private static final Field CHILDREN = field(AlternativesEntry.class.getSuperclass(), "children");

    private ShearableBlocks() {
    }

    public static List<Block> get() {
        return blocks;
    }

    public static void invalidate() {
        blocks = List.of();
    }

    public static void compute(MinecraftServer server) {
        ItemStack shears = Items.SHEARS.getDefaultInstance();
        ReloadableServerRegistries.Holder lootRegistries = server.reloadableRegistries();
        List<Block> result = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            Optional<ResourceKey<LootTable>> key = block.getLootTable();
            if (key.isPresent() && matches(lootRegistries.getLootTable(key.get()), lootRegistries, shears)) {
                result.add(block);
            }
        }
        result.add(Blocks.TRIPWIRE);
        blocks = List.copyOf(result);
    }

    private static boolean matches(
            @Nullable LootTable lootTable,
            ReloadableServerRegistries.Holder lootRegistries,
            ItemStack tool) {
        if (lootTable == null || lootTable == LootTable.EMPTY) {
            return false;
        }
        for (LootPool pool : poolsOf(lootTable)) {
            if (matchesPool(pool, lootRegistries, tool)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesPool(
            LootPool pool,
            ReloadableServerRegistries.Holder lootRegistries,
            ItemStack tool) {
        List<LootPoolEntryContainer> entries = entriesOf(pool);
        if (entries.isEmpty()) {
            return false;
        }
        if (PlatformCompat.matchesPoolCondition(pool, tool)) {
            return true;
        }
        for (LootPoolEntryContainer entry : entries) {
            if (matchesEntry(entry, lootRegistries, tool)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesEntry(
            LootPoolEntryContainer entry,
            ReloadableServerRegistries.Holder lootRegistries,
            ItemStack tool) {
        if (entry instanceof AlternativesEntry) {
            for (LootPoolEntryContainer child : childrenOf(entry)) {
                if (matchesEntry(child, lootRegistries, tool)) {
                    return true;
                }
            }
            return false;
        }
        if (entry instanceof NestedLootTable nested) {
            for (LootTable table : PlatformCompat.nestedLootTables(nested, lootRegistries)) {
                if (matches(table, lootRegistries, tool)) {
                    return true;
                }
            }
            return false;
        }
        return PlatformCompat.matchesEntryCondition(entry, tool);
    }

    private static List<LootPool> poolsOf(LootTable table) {
        List<LootPool> pools = value(POOLS, table);
        return pools == null ? List.of() : pools;
    }

    private static List<LootPoolEntryContainer> entriesOf(LootPool pool) {
        List<LootPoolEntryContainer> entries = value(ENTRIES, pool);
        return entries == null ? List.of() : entries;
    }

    private static List<LootPoolEntryContainer> childrenOf(LootPoolEntryContainer entry) {
        List<LootPoolEntryContainer> children = value(CHILDREN, entry);
        return children == null ? List.of() : children;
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
