package com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.HexFormat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Fixtures mirror Jade 15.11.1 BlockAccessorImpl.SyncData.STREAM_CODEC / RequestBlockPacket.CODEC at 41cc9019. */
class Jade15BlockRequestCodecTest {
    @BeforeAll
    static void bootstrapVanillaRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void decodesAByteBufferInUpstreamFieldOrder() {
        byte[] bytes = requestFixture(0);
        var request = Jade15BlockRequestCodec.decode(bytes, RegistryAccess.EMPTY);
        assertTrue(request.showDetails());
        assertEquals(new BlockPos(1, 63, -3), request.hit().getBlockPos());
        assertEquals(Blocks.STONE.defaultBlockState(), request.clientState());
        assertTrue(request.fakeBlock().isEmpty());
        assertEquals(java.util.List.of(0), request.providerIndices());
    }

    @Test
    void rejectsTruncatedTrailingAndMalformedProviderPayloads() {
        byte[] fixture = requestFixture(0);
        assertThrows(IllegalArgumentException.class,
                () -> Jade15BlockRequestCodec.decode(Arrays.copyOf(fixture, 1), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15BlockRequestCodec.decode(Arrays.copyOf(fixture, fixture.length + 1), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15BlockRequestCodec.decode(requestFixture(1), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15BlockRequestCodec.decode(HexFormat.of().parseHex("ff"), RegistryAccess.EMPTY));
    }

    @Test
    void rejectsProviderCountAboveTheBoundBeforeReadingTheList() {
        byte[] fixture = requestPrefixThenProviderCount(257);
        assertThrows(IllegalArgumentException.class,
                () -> Jade15BlockRequestCodec.decode(fixture, RegistryAccess.EMPTY));
    }

    /**
     * Produces the exact upstream sequence: showDetails, writeBlockHitResult,
     * idMapper(Block.BLOCK_STATE_REGISTRY), OPTIONAL_STREAM_CODEC ItemStack, provider-index list.
     */
    private static byte[] requestFixture(int providerIndex) {
        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ByteBufCodecs.BOOL.encode(output, true);
            output.writeBlockHitResult(new BlockHitResult(
                    new Vec3(1.5, 64.0, -2.5), Direction.UP, new BlockPos(1, 63, -3), false));
            ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY).encode(output, Blocks.STONE.defaultBlockState());
            ItemStack.OPTIONAL_STREAM_CODEC.encode(output, ItemStack.EMPTY);
            output.writeVarInt(1);
            output.writeVarInt(providerIndex);
            byte[] bytes = new byte[output.readableBytes()];
            output.readBytes(bytes);
            return bytes;
        } finally {
            output.release();
        }
    }

    private static byte[] requestPrefixThenProviderCount(int count) {
        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ByteBufCodecs.BOOL.encode(output, true);
            output.writeBlockHitResult(new BlockHitResult(
                    new Vec3(1.5, 64.0, -2.5), Direction.UP, new BlockPos(1, 63, -3), false));
            ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY).encode(output, Blocks.STONE.defaultBlockState());
            ItemStack.OPTIONAL_STREAM_CODEC.encode(output, ItemStack.EMPTY);
            output.writeVarInt(count);
            byte[] bytes = new byte[output.readableBytes()];
            output.readBytes(bytes);
            return bytes;
        } finally {
            output.release();
        }
    }
}
