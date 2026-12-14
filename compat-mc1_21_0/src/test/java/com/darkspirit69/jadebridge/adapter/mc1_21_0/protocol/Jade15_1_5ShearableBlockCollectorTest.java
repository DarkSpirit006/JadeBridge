package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Regression fixtures for Jade 15.1.5's vanilla-shear and loot-condition selection rules. */
class Jade15_1_5ShearableBlockCollectorTest {
    @BeforeAll
    static void bootstrapVanillaRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void mirrorsJadesDefaultShearsToolRulesBeforeLootTableCollection() {
        var shears = Items.SHEARS.getDefaultInstance();
        assertTrue(Jade15_1_5ShearableBlockCollector.isShearableWithoutLootTable(
                Blocks.TRIPWIRE.defaultBlockState(), shears));
        assertFalse(Jade15_1_5ShearableBlockCollector.isShearableWithoutLootTable(
                Blocks.OAK_LEAVES.defaultBlockState(), shears));
        assertFalse(Jade15_1_5ShearableBlockCollector.isShearableWithoutLootTable(
                Blocks.WHITE_WOOL.defaultBlockState(), shears));
        assertFalse(Jade15_1_5ShearableBlockCollector.isShearableWithoutLootTable(
                Blocks.STONE.defaultBlockState(), shears));
    }

    @Test
    void exposesTheFullRegistryLookupDescriptorForRuntimeDiagnostics() {
        String signatures = Jade15_1_5ShearableBlockCollector.runtimeRegistryOrThrowSignatures();
        assertFalse(signatures.equals("<method missing>"));
        assertTrue(signatures.contains(
                "descriptor=(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/core/"));
    }

    @Test
    void onlyConsidersSingleToolConditionLikeThePinnedJadeCollector() {
        var shears = Items.SHEARS.getDefaultInstance();
        assertFalse(Jade15_1_5ShearableBlockCollector.isCorrectConditions(List.of(), shears));
        assertFalse(Jade15_1_5ShearableBlockCollector.isCorrectConditions(
                java.util.Collections.nCopies(2, (LootItemCondition) null), shears));
    }
}
