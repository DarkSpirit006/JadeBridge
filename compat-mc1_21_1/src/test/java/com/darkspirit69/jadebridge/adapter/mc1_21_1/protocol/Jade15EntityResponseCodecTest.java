package com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.HexFormat;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import org.junit.jupiter.api.Test;

class Jade15EntityResponseCodecTest {
    @Test
    void encodesEntityIdAndJadeMobGrowthStreamDataUnderTheProviderUid() {
        CompoundTag response = decode(Jade15EntityResponseCodec.encode(RegistryAccess.EMPTY, 47, 700));
        assertEquals(47, response.getInt("EntityId"));
        assertTrue(response.get(Jade15EntityResponseCodec.MOB_GROWTH_PROVIDER_ID) instanceof ByteArrayTag);

        byte[] providerBytes = ((ByteArrayTag) response.get(Jade15EntityResponseCodec.MOB_GROWTH_PROVIDER_ID))
                .getAsByteArray();
        assertArrayEquals(HexFormat.of().parseHex("bc05"), providerBytes);
        RegistryFriendlyByteBuf providerData = new RegistryFriendlyByteBuf(
                Unpooled.wrappedBuffer(providerBytes), RegistryAccess.EMPTY);
        try {
            assertEquals(700, ByteBufCodecs.VAR_INT.decode(providerData));
            assertFalse(providerData.isReadable());
        } finally {
            providerData.release();
        }
    }

    @Test
    void emitsOnlyTheEntityIdWhenNoMobGrowthValueExists() {
        CompoundTag response = decode(Jade15EntityResponseCodec.encode(RegistryAccess.EMPTY, 47, null));
        assertEquals(47, response.getInt("EntityId"));
        assertFalse(response.contains(Jade15EntityResponseCodec.MOB_GROWTH_PROVIDER_ID));
    }

    @Test
    void rejectsInvalidResponseValues() {
        assertThrows(IllegalArgumentException.class,
                () -> Jade15EntityResponseCodec.encode(RegistryAccess.EMPTY, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15EntityResponseCodec.encode(RegistryAccess.EMPTY, 1, 0));
    }

    private static CompoundTag decode(byte[] bytes) {
        RegistryFriendlyByteBuf input = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), RegistryAccess.EMPTY);
        try {
            CompoundTag tag = ByteBufCodecs.COMPOUND_TAG.decode(input);
            assertFalse(input.isReadable());
            return tag;
        } finally {
            input.release();
        }
    }
}
