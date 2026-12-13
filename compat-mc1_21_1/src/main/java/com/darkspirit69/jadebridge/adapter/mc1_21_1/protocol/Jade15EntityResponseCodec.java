package com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;

/** Encodes Jade 15.11.1 ReceiveDataPacket data for the public mob-growth entity provider. */
public final class Jade15EntityResponseCodec {
    public static final String MOB_GROWTH_PROVIDER_ID = "minecraft:mob_growth";

    private Jade15EntityResponseCodec() {
    }

    /**
     * @param mobGrowthTicks remaining baby-growth ticks, or {@code null} when the target is not a baby
     */
    public static byte[] encode(RegistryAccess registryAccess, int entityId, Integer mobGrowthTicks) {
        if (entityId < 0) {
            throw new IllegalArgumentException("Negative server entity id: " + entityId);
        }
        if (mobGrowthTicks != null && mobGrowthTicks <= 0) {
            throw new IllegalArgumentException("Mob-growth ticks must be positive when present");
        }
        CompoundTag data = new CompoundTag();
        data.putInt("EntityId", entityId);
        if (mobGrowthTicks != null) {
            RegistryFriendlyByteBuf providerData = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryAccess);
            try {
                // Jade 15.11.1 MobGrowthProvider uses ByteBufCodecs.VAR_INT and
                // StreamServerDataProvider stores those bytes in a ByteArrayTag under its UID.
                ByteBufCodecs.VAR_INT.encode(providerData, mobGrowthTicks);
                byte[] encoded = new byte[providerData.readableBytes()];
                providerData.readBytes(encoded);
                data.put(MOB_GROWTH_PROVIDER_ID, new ByteArrayTag(encoded));
            } finally {
                providerData.release();
            }
        }

        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryAccess);
        try {
            ByteBufCodecs.COMPOUND_TAG.encode(output, data);
            byte[] bytes = new byte[output.readableBytes()];
            output.readBytes(bytes);
            return bytes;
        } finally {
            output.release();
        }
    }
}
