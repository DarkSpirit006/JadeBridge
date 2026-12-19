package com.darkspirit69.jadebridge.compat;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Minecraft 26.4 / Jade 26.4.x compatibility bridge:
 * {@code BlockHitResult.STREAM_CODEC}, {@code Holder}/{@code HolderSet} loot conditions,
 * {@code villager_restock} provider, and {@code COOLDOWN}-gated trial spawner cooldowns.
 */
public final class PlatformCompat {

    private PlatformCompat() {
    }

    public static String targetMinecraftVersion() {
        return "26.4";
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
}
