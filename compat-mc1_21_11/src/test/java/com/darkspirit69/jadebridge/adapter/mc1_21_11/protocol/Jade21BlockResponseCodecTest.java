package com.darkspirit69.jadebridge.adapter.mc1_21_11.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class Jade21BlockResponseCodecTest {
    @Test
    void encodesJadeReceiveDataCoordinatesBlockIdAndObjectNameStream() {
        byte[] componentBytes = new byte[] { 1, 2, 3, 4 };
        byte[] encoded = Jade21BlockResponseCodec.encode(
                RegistryAccess.EMPTY, new BlockPos(4, 65, -8), "minecraft:chest", componentBytes);
        RegistryFriendlyByteBuf input = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(encoded), RegistryAccess.EMPTY);
        try {
            CompoundTag tag = ByteBufCodecs.COMPOUND_TAG.decode(input);
            assertEquals(4, tag.getInt("x").orElseThrow());
            assertEquals(65, tag.getInt("y").orElseThrow());
            assertEquals(-8, tag.getInt("z").orElseThrow());
            assertEquals("minecraft:chest", tag.getString("BlockId").orElseThrow());
            assertArrayEquals(componentBytes, tag.getByteArray(Jade21BlockResponseCodec.OBJECT_NAME_PROVIDER_ID).orElseThrow());
        } finally {
            input.release();
        }
    }

    @Test
    void encodesRedstoneAsTheJadeVarIntStreamValue() {
        byte[] encoded = Jade21BlockResponseCodec.encode(
                RegistryAccess.EMPTY, new BlockPos(2, 70, 3), "minecraft:comparator", null, 15);
        RegistryFriendlyByteBuf input = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(encoded), RegistryAccess.EMPTY);
        try {
            CompoundTag tag = ByteBufCodecs.COMPOUND_TAG.decode(input);
            byte[] signalBytes = tag.getByteArray(Jade21BlockResponseCodec.REDSTONE_PROVIDER_ID).orElseThrow();
            RegistryFriendlyByteBuf signal = new RegistryFriendlyByteBuf(
                    Unpooled.wrappedBuffer(signalBytes), RegistryAccess.EMPTY);
            try {
                assertEquals(15, ByteBufCodecs.VAR_INT.decode(signal));
                assertFalse(signal.isReadable());
            } finally {
                signal.release();
            }
        } finally {
            input.release();
        }
        assertThrows(IllegalArgumentException.class, () -> Jade21BlockResponseCodec.encode(
                RegistryAccess.EMPTY, BlockPos.ZERO, "minecraft:comparator", null, 16));
    }

    @Test
    void omitsObjectNameWhenProviderHasNoData() {
        byte[] encoded = Jade21BlockResponseCodec.encode(
                RegistryAccess.EMPTY, new BlockPos(0, 0, 0), "minecraft:stone", null);
        RegistryFriendlyByteBuf input = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(encoded), RegistryAccess.EMPTY);
        try {
            CompoundTag tag = ByteBufCodecs.COMPOUND_TAG.decode(input);
            assertFalse(tag.contains(Jade21BlockResponseCodec.OBJECT_NAME_PROVIDER_ID));
            assertFalse(tag.contains(Jade21BlockResponseCodec.REDSTONE_PROVIDER_ID));
        } finally {
            input.release();
        }
    }
}
