package com.darkspirit69.jadebridge.adapter.mc1_21_11.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.HexFormat;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class Jade21EntityResponseCodecTest {
    private static RegistryAccess registryAccess;

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registryAccess = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    @Test
    void encodesEntityIdAndJadeMobGrowthStreamDataUnderTheProviderUid() {
        CompoundTag response = decode(Jade21EntityResponseCodec.encode(registryAccess, 47, 700));
        assertEquals(47, response.getInt("EntityId").orElseThrow());
        assertTrue(response.get(Jade21EntityResponseCodec.MOB_GROWTH_PROVIDER_ID) instanceof ByteArrayTag);

        byte[] providerBytes = ((ByteArrayTag) response.get(Jade21EntityResponseCodec.MOB_GROWTH_PROVIDER_ID))
                .getAsByteArray();
        assertArrayEquals(HexFormat.of().parseHex("bc05"), providerBytes);
        RegistryFriendlyByteBuf providerData = new RegistryFriendlyByteBuf(
                Unpooled.wrappedBuffer(providerBytes), registryAccess);
        try {
            assertEquals(700, ByteBufCodecs.VAR_INT.decode(providerData));
            assertFalse(providerData.isReadable());
        } finally {
            providerData.release();
        }
    }

    @Test
    void encodesVisibleEffectsWithThePinnedJade2104ListCodec() {
        MobEffectInstance effect = new MobEffectInstance(MobEffects.SPEED, 1200, 1);
        CompoundTag response = decode(Jade21EntityResponseCodec.encode(registryAccess, 47, null, List.of(effect)));
        assertEquals(47, response.getInt("EntityId").orElseThrow());
        assertTrue(response.get(Jade21EntityResponseCodec.STATUS_EFFECTS_PROVIDER_ID) instanceof ByteArrayTag);

        byte[] providerBytes = ((ByteArrayTag) response.get(Jade21EntityResponseCodec.STATUS_EFFECTS_PROVIDER_ID))
                .getAsByteArray();
        RegistryFriendlyByteBuf providerData = new RegistryFriendlyByteBuf(
                Unpooled.wrappedBuffer(providerBytes), registryAccess);
        try {
            List<MobEffectInstance> decoded = ByteBufCodecs
                    .<RegistryFriendlyByteBuf, MobEffectInstance>list()
                    .apply(MobEffectInstance.STREAM_CODEC)
                    .decode(providerData);
            assertEquals(1, decoded.size());
            assertEquals(1200, decoded.get(0).getDuration());
            assertEquals(1, decoded.get(0).getAmplifier());
            assertFalse(providerData.isReadable());
        } finally {
            providerData.release();
        }
    }

    @Test
    void emitsOnlyTheEntityIdWhenNoProviderValueExists() {
        CompoundTag response = decode(Jade21EntityResponseCodec.encode(registryAccess, 47, null));
        assertEquals(47, response.getInt("EntityId").orElseThrow());
        assertFalse(response.contains(Jade21EntityResponseCodec.MOB_GROWTH_PROVIDER_ID));
        assertFalse(response.contains(Jade21EntityResponseCodec.STATUS_EFFECTS_PROVIDER_ID));
    }

    @Test
    void rejectsInvalidResponseValuesAndExcessiveEffectCount() {
        assertThrows(IllegalArgumentException.class,
                () -> Jade21EntityResponseCodec.encode(registryAccess, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> Jade21EntityResponseCodec.encode(registryAccess, 1, 0));
        assertThrows(IllegalArgumentException.class,
                () -> Jade21EntityResponseCodec.encode(registryAccess, 1, null,
                        java.util.Collections.nCopies(Jade21EntityResponseCodec.MAX_EFFECTS + 1,
                                new MobEffectInstance(MobEffects.SPEED, 1))));
    }

    private static CompoundTag decode(byte[] bytes) {
        RegistryFriendlyByteBuf input = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), registryAccess);
        try {
            CompoundTag tag = ByteBufCodecs.COMPOUND_TAG.decode(input);
            assertFalse(input.isReadable());
            return tag;
        } finally {
            input.release();
        }
    }
}
