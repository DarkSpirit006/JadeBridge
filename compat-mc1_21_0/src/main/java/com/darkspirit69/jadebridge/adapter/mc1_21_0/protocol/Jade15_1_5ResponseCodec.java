package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Jade 15.1.5's legacy receive-data layout: coordinates and vanilla provider values
 * are top-level NBT fields, not stream-provider byte-array entries.
 */
public final class Jade15_1_5ResponseCodec {
    private Jade15_1_5ResponseCodec() {
    }

    public static CompoundTag blockData(BlockPos position, String blockId, Tag givenName) {
        Objects.requireNonNull(position, "position");
        if (blockId == null || blockId.isBlank()) {
            throw new IllegalArgumentException("Block id must not be blank");
        }
        CompoundTag data = new CompoundTag();
        data.putInt("x", position.getX());
        data.putInt("y", position.getY());
        data.putInt("z", position.getZ());
        data.putString("BlockId", blockId);
        if (givenName != null) {
            data.put("given_name", givenName.copy());
        }
        return data;
    }

    public static CompoundTag entityData(int entityId, Integer growingTime, Tag mobEffects) {
        if (entityId < 0) {
            throw new IllegalArgumentException("Entity id must be non-negative");
        }
        if (growingTime != null && growingTime <= 0) {
            throw new IllegalArgumentException("Growing time must be positive when present");
        }
        CompoundTag data = new CompoundTag();
        data.putInt("EntityId", entityId);
        if (growingTime != null) {
            data.putInt("GrowingTime", growingTime);
        }
        if (mobEffects != null) {
            data.put("mob_effects", mobEffects.copy());
        }
        return data;
    }

    public static byte[] encode(RegistryAccess registryAccess, CompoundTag data) {
        Objects.requireNonNull(registryAccess, "registryAccess");
        Objects.requireNonNull(data, "data");
        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(
                io.netty.buffer.Unpooled.buffer(), registryAccess);
        try {
            ByteBufCodecs.COMPOUND_TAG.encode(output, data);
            byte[] payload = new byte[output.readableBytes()];
            output.readBytes(payload);
            return payload;
        } finally {
            output.release();
        }
    }
}
