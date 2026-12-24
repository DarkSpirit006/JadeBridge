package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Regression tests for Jade 15.1.5's top-level NBT response layout. */
class Jade15_1_5ResponseCodecTest {
    private static RegistryAccess registryAccess;

    @BeforeAll
    static void bootstrapVanillaRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registryAccess = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    @Test
    void encodesBlockCoordinatesIdentityAndLegacyCustomNameField() {
        var givenName = StringTag.valueOf("{\"text\":\"Quarry Chest\"}");
        byte[] payload = Jade15_1_5ResponseCodec.encode(registryAccess,
                Jade15_1_5ResponseCodec.blockData(new BlockPos(4, 65, -2), "minecraft:chest", givenName));
        CompoundTag decoded = decode(payload);

        assertEquals(4, decoded.getInt("x"));
        assertEquals(65, decoded.getInt("y"));
        assertEquals(-2, decoded.getInt("z"));
        assertEquals("minecraft:chest", decoded.getString("BlockId"));
        assertEquals(givenName, decoded.get("given_name"));
    }

    @Test
    void encodesLegacyGrowthAndPotionFieldsAtTopLevelRatherThanProviderByteArrays() {
        List<MobEffectInstance> effects = List.of(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1_200, 1));
        var ops = RegistryOps.create(NbtOps.INSTANCE, registryAccess);
        var mobEffects = MobEffectInstance.CODEC.listOf().encodeStart(ops, effects).result().orElseThrow();
        byte[] payload = Jade15_1_5ResponseCodec.encode(registryAccess,
                Jade15_1_5ResponseCodec.entityData(47, 1_200, mobEffects));
        CompoundTag decoded = decode(payload);

        assertEquals(47, decoded.getInt("EntityId"));
        assertEquals(1_200, decoded.getInt("GrowingTime"));
        assertFalse(decoded.get("GrowingTime") instanceof net.minecraft.nbt.ByteArrayTag);
        assertFalse(decoded.get("mob_effects") instanceof net.minecraft.nbt.ByteArrayTag);
        List<MobEffectInstance> decodedEffects = MobEffectInstance.CODEC.listOf()
                .parse(ops, decoded.get("mob_effects")).result().orElseThrow();
        assertEquals(1, decodedEffects.size());
        assertEquals(1_200, decodedEffects.getFirst().getDuration());
        assertEquals(1, decodedEffects.getFirst().getAmplifier());
    }

    @Test
    void omitsAbsentProvidersAndRejectsInvalidEntityValues() {
        CompoundTag decoded = decode(Jade15_1_5ResponseCodec.encode(registryAccess,
                Jade15_1_5ResponseCodec.entityData(47, null, null)));
        assertEquals(47, decoded.getInt("EntityId"));
        assertFalse(decoded.contains("GrowingTime"));
        assertFalse(decoded.contains("mob_effects"));

        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5ResponseCodec.entityData(-1, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5ResponseCodec.entityData(47, 0, null));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5ResponseCodec.blockData(BlockPos.ZERO, " ", null));
    }

    private static CompoundTag decode(byte[] payload) {
        RegistryFriendlyByteBuf input = new RegistryFriendlyByteBuf(
                Unpooled.wrappedBuffer(payload), registryAccess);
        try {
            CompoundTag result = ByteBufCodecs.COMPOUND_TAG.decode(input);
            assertFalse(input.isReadable(), "response payload must be fully consumed");
            return result;
        } finally {
            input.release();
        }
    }
}
