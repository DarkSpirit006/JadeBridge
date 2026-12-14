package com.darkspirit69.jadebridge.adapter.mc1_21_11.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Byte fixtures follow Jade 21.1.6 BlockAccessorImpl.SyncData / RequestBlockPacket at 31563859c116507babfe2824fe34979a597cab5b. */
class Jade21BlockRequestCodecTest {
    @BeforeAll
    static void bootstrapVanillaRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void decodesUpstreamFieldOrderAndProviderIds() {
        var request = Jade21BlockRequestCodec.decode(fixture(0), RegistryAccess.EMPTY);
        assertTrue(request.showDetails());
        assertEquals(new BlockPos(1, 63, -3), request.hit().getBlockPos());
        assertEquals(Blocks.STONE.defaultBlockState(), request.clientState());
        assertTrue(request.fakeBlock().isEmpty());
        assertTrue(request.syncData().isEmpty());
        assertEquals(java.util.List.of(0), request.providerIndices());
    }

    @Test
    void decodesRedstoneProviderIndexWithoutChangingProviderOrder() {
        var request = Jade21BlockRequestCodec.decode(fixtureWithProviders(1, 0), RegistryAccess.EMPTY);
        assertEquals(java.util.List.of(1, 0), request.providerIndices());
    }

    @Test
    void rejectsTruncatedTrailingUnknownDuplicateAndOversizedPayloads() {
        byte[] valid = fixture(0);
        assertThrows(IllegalArgumentException.class,
                () -> Jade21BlockRequestCodec.decode(Arrays.copyOf(valid, 1), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade21BlockRequestCodec.decode(Arrays.copyOf(valid, valid.length + 1), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade21BlockRequestCodec.decode(fixture(2), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade21BlockRequestCodec.decode(fixtureWithProviders(0, 0), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade21BlockRequestCodec.decode(fixtureWithCount(257), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade21BlockRequestCodec.decode(new byte[Jade21BlockRequestCodec.MAX_PACKET_BYTES + 1], RegistryAccess.EMPTY));
    }

    private static byte[] fixture(int provider) {
        return fixtureWithProviders(provider);
    }

    private static byte[] fixtureWithProviders(int... providers) {
        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ByteBufCodecs.BOOL.encode(output, true);
            output.writeBlockHitResult(new BlockHitResult(
                    new Vec3(1.5, 64.0, -2.5), Direction.UP, new BlockPos(1, 63, -3), false));
            ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY).encode(output, Blocks.STONE.defaultBlockState());
            ItemStack.OPTIONAL_STREAM_CODEC.encode(output, ItemStack.EMPTY);
            ByteBufCodecs.COMPOUND_TAG.encode(output, new CompoundTag());
            output.writeVarInt(providers.length);
            for (int provider : providers) {
                output.writeVarInt(provider);
            }
            byte[] bytes = new byte[output.readableBytes()];
            output.readBytes(bytes);
            return bytes;
        } finally {
            output.release();
        }
    }

    private static byte[] fixtureWithCount(int count) {
        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ByteBufCodecs.BOOL.encode(output, true);
            output.writeBlockHitResult(new BlockHitResult(
                    new Vec3(1.5, 64.0, -2.5), Direction.UP, new BlockPos(1, 63, -3), false));
            ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY).encode(output, Blocks.STONE.defaultBlockState());
            ItemStack.OPTIONAL_STREAM_CODEC.encode(output, ItemStack.EMPTY);
            ByteBufCodecs.COMPOUND_TAG.encode(output, new CompoundTag());
            output.writeVarInt(count);
            byte[] bytes = new byte[output.readableBytes()];
            output.readBytes(bytes);
            return bytes;
        } finally {
            output.release();
        }
    }
}
