package com.darkspirit69.jadebridge.adapter.mc1_21_7.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Literal golden verified from fabric-19.1.1 at c5877db55ba68a649236b7d25677d85e7124c4c1:
 * Request files are byte-identical to fabric-19.0.1 at 20facf3c3ab60e45fa7ee19d6dd0a38756c61025.
 * BlockAccessorImpl.java:249-260 and RequestBlockPacket.java:20-32.
 */
class Jade19BlockRequestCodecTest {
    // BOOL; packed BlockPos(1,63,-3); Direction.UP; relative hit floats (0.5,1.0,0.5);
    // inside=false; worldBorder=false; stone state id=1; empty ItemStack; provider list [0].
    private static final byte[] UPSTREAM_REQUEST_FIXTURE = HexFormat.of().parseHex(
            "01"
                    + "0000007fffffd03f"
                    + "01"
                    + "3f0000003f8000003f000000"
                    + "00"
                    + "00"
                    + "01"
                    + "00"
                    + "0100");

    @BeforeAll
    static void bootstrapVanillaRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void handConstructedUpstreamPayloadMatchesGoldenBytes() {
        assertArrayEquals(UPSTREAM_REQUEST_FIXTURE, fixtureWithProviders(0));
    }

    @Test
    void decodesGoldenUpstreamPayloadAndEveryField() {
        var request = Jade19BlockRequestCodec.decode(UPSTREAM_REQUEST_FIXTURE, RegistryAccess.EMPTY);

        assertTrue(request.showDetails());
        assertEquals(HitResult.Type.BLOCK, request.hit().getType());
        assertEquals(new BlockPos(1, 63, -3), request.hit().getBlockPos());
        assertEquals(Direction.UP, request.hit().getDirection());
        assertEquals(1.5, request.hit().getLocation().x());
        assertEquals(64.0, request.hit().getLocation().y());
        assertEquals(-2.5, request.hit().getLocation().z());
        assertFalse(request.hit().isInside());
        assertFalse(request.hit().isWorldBorderHit());
        assertEquals(Blocks.STONE.defaultBlockState(), request.clientState());
        assertTrue(request.fakeBlock().isEmpty());
        assertEquals(List.of(Jade19BlockRequestCodec.OBJECT_NAME_PROVIDER_INDEX), request.providerIndices());
    }

    @Test
    void rejectsMalformedTruncatedTrailingAndOversizedPayloads() {
        byte[] valid = UPSTREAM_REQUEST_FIXTURE;
        byte[] oversized = new byte[Jade19BlockRequestCodec.MAX_PACKET_BYTES + 1];
        assertThrows(IllegalArgumentException.class,
                () -> Jade19BlockRequestCodec.decode(Arrays.copyOf(valid, valid.length - 1), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade19BlockRequestCodec.decode(Arrays.copyOf(valid, valid.length + 1), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade19BlockRequestCodec.decode(fixtureWithProviders(1), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade19BlockRequestCodec.decode(fixtureWithProviders(0, 0), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade19BlockRequestCodec.decode(fixtureWithCount(257), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade19BlockRequestCodec.decode(oversized, RegistryAccess.EMPTY));
    }

    /** Writes upstream primitives directly, without the decoder or FriendlyByteBuf field helpers. */
    private static byte[] fixtureWithProviders(int... providers) {
        ByteBuf output = Unpooled.buffer();
        try {
            writeUpstreamSyncData(output);
            writeVarInt(output, providers.length);
            for (int provider : providers) {
                writeVarInt(output, provider);
            }
            return readBytes(output);
        } finally {
            output.release();
        }
    }

    private static byte[] fixtureWithCount(int count) {
        ByteBuf output = Unpooled.buffer();
        try {
            writeUpstreamSyncData(output);
            writeVarInt(output, count);
            return readBytes(output);
        } finally {
            output.release();
        }
    }

    private static void writeUpstreamSyncData(ByteBuf output) {
        output.writeBoolean(true);
        output.writeLong((1L << 38) | ((-3L & 0x3FFFFFFL) << 12) | 63L);
        writeVarInt(output, 1); // Direction.UP ordinal, as written by writeEnum.
        output.writeFloat(0.5F);
        output.writeFloat(1.0F);
        output.writeFloat(0.5F);
        output.writeBoolean(false);
        output.writeBoolean(false); // MC 1.21.2+ world-border hit flag.
        writeVarInt(output, 1); // Blocks.STONE.defaultBlockState() registry id.
        output.writeByte(0); // ItemStack.OPTIONAL_STREAM_CODEC: absent.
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
