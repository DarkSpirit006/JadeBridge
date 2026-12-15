package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class Jade15_1_5RequestCodecTest {
    @BeforeAll
    static void bootstrapVanillaRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void decodesUpstreamBlockSyncDataInItsExactNoProviderSuffixShape() {
        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        byte[] payload;
        try {
            ByteBufCodecs.BOOL.encode(output, true);
            output.writeBlockHitResult(new BlockHitResult(new Vec3(1.5, 64.0, -2.5), Direction.UP,
                    new BlockPos(1, 63, -3), false));
            ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY).encode(output, Blocks.STONE.defaultBlockState());
            ItemStack.OPTIONAL_STREAM_CODEC.encode(output, ItemStack.EMPTY);
            payload = new byte[output.readableBytes()];
            output.readBytes(payload);
        } finally {
            output.release();
        }

        var decoded = Jade15_1_5BlockRequestCodec.decode(payload, RegistryAccess.EMPTY);
        assertTrue(decoded.showDetails());
        assertEquals(new BlockPos(1, 63, -3), decoded.hit().getBlockPos());
        assertEquals(Blocks.STONE.defaultBlockState(), decoded.clientState());
        assertTrue(decoded.fakeBlock().isEmpty());
    }

    @Test
    void decodesUpstreamEntitySyncDataAndRejectsTrailingOrInvalidInputs() {
        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        byte[] payload;
        try {
            ByteBufCodecs.BOOL.encode(output, false);
            ByteBufCodecs.VAR_INT.encode(output, 9);
            ByteBufCodecs.VAR_INT.encode(output, -1);
            ByteBufCodecs.VECTOR3F.encode(output, new Vector3f(1.0f, 2.0f, 3.0f));
            payload = new byte[output.readableBytes()];
            output.readBytes(payload);
        } finally {
            output.release();
        }
        var decoded = Jade15_1_5EntityRequestCodec.decode(payload, RegistryAccess.EMPTY);
        assertFalse(decoded.showDetails());
        assertEquals(9, decoded.entityId());
        assertEquals(-1, decoded.partIndex());
        assertEquals(new Vector3f(1.0f, 2.0f, 3.0f), decoded.hit());

        byte[] trailing = Arrays.copyOf(payload, payload.length + 1);
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5EntityRequestCodec.decode(trailing, RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5EntityRequestCodec.decode(new byte[] {0, (byte) 0xff, (byte) 0xff,
                        (byte) 0xff, (byte) 0xff, 0x0f}, RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5EntityRequestCodec.decode(new byte[32 * 1024 + 1], RegistryAccess.EMPTY));
    }

    @Test
    void blockDecoderRejectsTruncatedAndOversizedInput() {
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5BlockRequestCodec.decode(new byte[0], RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5BlockRequestCodec.decode(new byte[] {0}, RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5BlockRequestCodec.decode(new byte[32 * 1024 + 1], RegistryAccess.EMPTY));
    }
}
