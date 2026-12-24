package com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import org.junit.jupiter.api.Test;

/** Mirrors Jade 15.11.1 ReceiveDataPacket.CODEC and BlockAccessorImpl response keys. */
class Jade15BlockResponseCodecTest {
    @Test
    void encodesBlockPositionIdAndRequestedObjectNameInTheReceiveDataCompound() {
        byte[] objectNameComponentBytes = {0x02, 0x03, 0x04};
        byte[] fixture = Jade15BlockResponseCodec.encode(
                RegistryAccess.EMPTY, new BlockPos(4, 65, -2), "minecraft:chest", objectNameComponentBytes);
        CompoundTag decoded = decode(fixture);

        assertEquals(4, decoded.getInt("x"));
        assertEquals(65, decoded.getInt("y"));
        assertEquals(-2, decoded.getInt("z"));
        assertEquals("minecraft:chest", decoded.getString("BlockId"));
        assertArrayEquals(objectNameComponentBytes,
                ((ByteArrayTag) decoded.get(Jade15BlockResponseCodec.OBJECT_NAME_PROVIDER_ID)).getAsByteArray());
    }

    @Test
    void omitsObjectNameFieldWhenNoCustomNameProviderValueExists() {
        CompoundTag decoded = decode(Jade15BlockResponseCodec.encode(
                RegistryAccess.EMPTY, new BlockPos(0, 64, 0), "minecraft:stone", null));
        assertNull(decoded.get(Jade15BlockResponseCodec.OBJECT_NAME_PROVIDER_ID));
        assertNotNull(decoded.get("BlockId"));
    }

    private static CompoundTag decode(byte[] bytes) {
        RegistryFriendlyByteBuf input = new RegistryFriendlyByteBuf(
                Unpooled.wrappedBuffer(bytes), RegistryAccess.EMPTY);
        try {
            CompoundTag tag = ByteBufCodecs.COMPOUND_TAG.decode(input);
            assertEquals(0, input.readableBytes());
            return tag;
        } finally {
            input.release();
        }
    }
}
