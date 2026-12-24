package com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.core.RegistryAccess;

/** Encodes the CompoundTag body of Jade 15.11.1 ReceiveDataPacket.CODEC. */
public final class Jade15BlockResponseCodec {
    public static final String OBJECT_NAME_PROVIDER_ID = "jade:object_name";

    private Jade15BlockResponseCodec() {
    }

    public static byte[] encode(
            RegistryAccess registryAccess,
            BlockPos position,
            String blockId,
            byte[] encodedObjectNameOrNull) {
        CompoundTag data = new CompoundTag();
        data.putInt("x", position.getX());
        data.putInt("y", position.getY());
        data.putInt("z", position.getZ());
        data.putString("BlockId", blockId);
        if (encodedObjectNameOrNull != null) {
            data.put(OBJECT_NAME_PROVIDER_ID, new ByteArrayTag(encodedObjectNameOrNull.clone()));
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
