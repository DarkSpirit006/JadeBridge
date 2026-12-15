package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.HexFormat;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Block literal golden verified from neoforge-15.1.5 at ea835b1e6c43a041966af897d98ae202a39eee42:
 * BlockAccessorImpl.java:249-260 and RequestBlockPacket.java:9-15 (no provider suffix).
 */
class Jade15_1_5RequestCodecTest {
    // BOOL; packed BlockPos(1,63,-3); Direction.UP; relative hit floats (0.5,1.0,0.5);
    // inside=false; stone state id=1; empty ItemStack. MC 1.21.0 has no world-border flag.
    private static final byte[] UPSTREAM_BLOCK_REQUEST_FIXTURE = HexFormat.of().parseHex(
            "01"
                    + "0000007fffffd03f"
                    + "01"
                    + "3f0000003f8000003f000000"
                    + "00"
                    + "01"
                    + "00");

    @BeforeAll
    static void bootstrapVanillaRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void handConstructedBlockPayloadMatchesGoldenBytes() {
        assertArrayEquals(UPSTREAM_BLOCK_REQUEST_FIXTURE, blockFixtureWithStateId(1));
    }

    @Test
    void decodesGoldenBlockPayloadAndEveryField() {
        var decoded = Jade15_1_5BlockRequestCodec.decode(UPSTREAM_BLOCK_REQUEST_FIXTURE, RegistryAccess.EMPTY);

        assertTrue(decoded.showDetails());
        assertEquals(HitResult.Type.BLOCK, decoded.hit().getType());
        assertEquals(new BlockPos(1, 63, -3), decoded.hit().getBlockPos());
        assertEquals(Direction.UP, decoded.hit().getDirection());
        assertEquals(1.5, decoded.hit().getLocation().x());
        assertEquals(64.0, decoded.hit().getLocation().y());
        assertEquals(-2.5, decoded.hit().getLocation().z());
        assertFalse(decoded.hit().isInside());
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
    void blockDecoderRejectsMalformedTruncatedTrailingAndOversizedPayloads() {
        byte[] valid = UPSTREAM_BLOCK_REQUEST_FIXTURE;
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5BlockRequestCodec.decode(new byte[0], RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5BlockRequestCodec.decode(blockFixtureWithStateId(-1), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5BlockRequestCodec.decode(Arrays.copyOf(valid, valid.length - 1), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5BlockRequestCodec.decode(Arrays.copyOf(valid, valid.length + 1), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5BlockRequestCodec.decode(new byte[32 * 1024 + 1], RegistryAccess.EMPTY));
    }

    /** Writes upstream primitives directly, without the decoder or FriendlyByteBuf field helpers. */
    private static byte[] blockFixtureWithStateId(int blockStateId) {
        ByteBuf output = Unpooled.buffer();
        try {
            output.writeBoolean(true);
            output.writeLong((1L << 38) | ((-3L & 0x3FFFFFFL) << 12) | 63L);
            writeVarInt(output, 1); // Direction.UP ordinal, as written by writeEnum.
            output.writeFloat(0.5F);
            output.writeFloat(1.0F);
            output.writeFloat(0.5F);
            output.writeBoolean(false); // Inside flag; MC 1.21.0 writes no world-border flag.
            writeVarInt(output, blockStateId); // Blocks.STONE.defaultBlockState() registry id is 1.
            output.writeByte(0); // ItemStack.OPTIONAL_STREAM_CODEC: absent.
            return readBytes(output);
        } finally {
            output.release();
        }
    }

    private static void writeVarInt(ByteBuf output, int value) {
        while ((value & ~0x7F) != 0) {
            output.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        output.writeByte(value);
    }

    private static byte[] readBytes(ByteBuf output) {
        byte[] bytes = new byte[output.readableBytes()];
        output.readBytes(bytes);
        return bytes;
    }
}
