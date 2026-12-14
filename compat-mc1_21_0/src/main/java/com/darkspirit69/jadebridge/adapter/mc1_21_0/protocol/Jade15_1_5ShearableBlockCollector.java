package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import com.mojang.datafixers.util.Either;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.storage.loot.predicates.AnyOfCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.MatchTool;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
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
    private static final Field TABLE_POOLS = field(LootTable.class, "pools");
    private static final Field POOL_ENTRIES = field(LootPool.class, "entries");
    private static final Field ENTRY_CONDITIONS = field(LootPoolEntryContainer.class, "conditions");
    private static final Field ALTERNATIVE_CHILDREN = field(AlternativesEntry.class.getSuperclass(), "children");
    private static final Field NESTED_CONTENTS = field(NestedLootTable.class, "contents");
    private static final Field ANY_OF_TERMS = field(AnyOfCondition.class.getSuperclass(), "terms");

    private Jade15_1_5ShearableBlockCollector() {
    }

    public static List<Block> collect(RegistryAccess registryAccess) {
        Registry<LootTable> lootTables = lootTableRegistry(registryAccess);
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

    /**
     * Reports the actual runtime method descriptors without linking this adapter to one
     * version's covariant return type. This is logged by the Paper 1.21 smoke adapter.
     */
    public static String runtimeRegistryOrThrowSignatures() {
        List<String> signatures = Arrays.stream(RegistryAccess.class.getMethods())
                .filter(method -> method.getName().equals("registryOrThrow"))
                .filter(method -> Arrays.equals(method.getParameterTypes(), new Class<?>[] {ResourceKey.class}))
                .map(method -> method.getReturnType().getName() + " " + RegistryAccess.class.getName()
                        + ".registryOrThrow(" + ResourceKey.class.getName() + ") descriptor="
                        + methodDescriptor(method)
                        + (method.isBridge() ? " [bridge]" : ""))
                .distinct()
                .sorted()
                .toList();
        return signatures.isEmpty() ? "<method missing>" : String.join("; ", signatures);
    }

    private static String methodDescriptor(Method method) {
        return "(" + Arrays.stream(method.getParameterTypes())
                .map(Jade15_1_5ShearableBlockCollector::typeDescriptor)
                .collect(java.util.stream.Collectors.joining()) + ")"
                + typeDescriptor(method.getReturnType());
    }

    private static String typeDescriptor(Class<?> type) {
        if (type.isArray()) {
            return type.getName().replace('.', '/');
        }
        if (type.isPrimitive()) {
            if (type == void.class) return "V";
            if (type == boolean.class) return "Z";
            if (type == byte.class) return "B";
            if (type == char.class) return "C";
            if (type == short.class) return "S";
            if (type == int.class) return "I";
            if (type == long.class) return "J";
            if (type == float.class) return "F";
            if (type == double.class) return "D";
        }
        return "L" + type.getName().replace('.', '/') + ";";
    }

    @SuppressWarnings("unchecked")
    private static Registry<LootTable> lootTableRegistry(RegistryAccess registryAccess) {
        Method method = Arrays.stream(RegistryAccess.class.getMethods())
                .filter(candidate -> candidate.getName().equals("registryOrThrow"))
                .filter(candidate -> Arrays.equals(candidate.getParameterTypes(), new Class<?>[] {ResourceKey.class}))
                .sorted(Comparator.comparing(Method::isBridge))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Runtime RegistryAccess has no registryOrThrow(ResourceKey) method: "
                                + runtimeRegistryOrThrowSignatures()));
        try {
            Object result = method.invoke(registryAccess, Registries.LOOT_TABLE);
            if (!(result instanceof Registry<?> registry)) {
                throw new IllegalStateException("Runtime registryOrThrow returned "
                        + (result == null ? "null" : result.getClass().getName())
                        + ", not a Registry; signatures: " + runtimeRegistryOrThrowSignatures());
            }
            return (Registry<LootTable>) registry;
        } catch (IllegalAccessException | InvocationTargetException e) {
            Throwable cause = e instanceof InvocationTargetException invocation && invocation.getCause() != null
                    ? invocation.getCause() : e;
            throw new IllegalStateException("Could not invoke runtime RegistryAccess.registryOrThrow(ResourceKey); "
                    + "signatures: " + runtimeRegistryOrThrowSignatures(), cause);
        }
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
            for (LootPool pool : Jade15_1_5ShearableBlockCollector.<LootPool>values(TABLE_POOLS, table)) {
                for (LootPoolEntryContainer entry : Jade15_1_5ShearableBlockCollector.<LootPoolEntryContainer>values(POOL_ENTRIES, pool)) {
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
            for (LootPoolEntryContainer child : Jade15_1_5ShearableBlockCollector.<LootPoolEntryContainer>values(ALTERNATIVE_CHILDREN, alternatives)) {
                if (matches(child, registry, tool, depth, active)) {
                    return true;
                }
            }
            return false;
        }
        if (entry instanceof NestedLootTable nested) {
            Object rawContents = value(NESTED_CONTENTS, nested);
            if (!(rawContents instanceof Either<?, ?> contents)) {
                return false;
            }
            LootTable child;
            if (contents.left().isPresent()) {
                Object key = contents.left().orElseThrow();
                if (!(key instanceof ResourceKey<?> resourceKey)) {
                    return false;
                }
                @SuppressWarnings("unchecked")
                ResourceKey<LootTable> lootTableKey = (ResourceKey<LootTable>) resourceKey;
                child = registry.get(lootTableKey);
            } else {
                Object inlineTable = contents.right().orElse(null);
                child = inlineTable instanceof LootTable lootTable ? lootTable : null;
            }
            return matches(child, registry, tool, depth + 1, active);
        }
        return isCorrectConditions(values(ENTRY_CONDITIONS, entry), tool);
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
            for (LootItemCondition child : Jade15_1_5ShearableBlockCollector.<LootItemCondition>values(ANY_OF_TERMS, anyOf)) {
                if (isCorrectConditions(List.of(child), tool)) {
                    return true;
                }
            }
        }
        return isShearsDigAbility(condition);
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> values(Field field, Object owner) {
        Object value = value(field, owner);
        return value instanceof List<?> list ? (List<T>) list : List.of();
    }

    private static Object value(Field field, Object owner) {
        try {
            return field.get(owner);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    private static Field field(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            throw new ExceptionInInitializerError(exception);
        }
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
