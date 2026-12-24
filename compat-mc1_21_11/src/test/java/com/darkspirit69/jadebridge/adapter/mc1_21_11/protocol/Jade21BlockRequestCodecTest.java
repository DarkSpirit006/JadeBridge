package com.darkspirit69.jadebridge.adapter.mc1_21_11.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Golden fixture verified from fabric-21.1.6 at b068e32393fd8239cc0cbb28def5454033dc7360:
 * BlockAccessorImpl.java:255-274 and RequestBlockPacket.java:17-29.
 */
class Jade21BlockRequestCodecTest {
    // BOOL, BlockHitResult, optional ItemStack, CompoundTag {Answer:42}, then provider list [0].
    // There is deliberately no block-state registry id between the hit result and item stack.
    private static final byte[] UPSTREAM_REQUEST_FIXTURE = HexFormat.of().parseHex(
            "01"
                    + "0000007fffffd03f"
                    + "01"
                    + "3f0000003f8000003f000000"
                    + "00"
                    + "00"
                    + "00"
                    + "0a030006416e737765720000002a00"
                    + "0100");

    @BeforeAll
    static void bootstrapVanillaRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void handConstructedUpstreamPayloadMatchesGoldenBytes() {
        assertArrayEquals(UPSTREAM_REQUEST_FIXTURE, fixture(0));
    }

    @Test
    void decodesGoldenUpstreamPayloadWithoutBlockStateId() {
        var request = Jade21BlockRequestCodec.decode(UPSTREAM_REQUEST_FIXTURE, RegistryAccess.EMPTY);

        assertTrue(request.showDetails());
        assertEquals(new BlockPos(1, 63, -3), request.hit().getBlockPos());
        assertEquals(Direction.UP, request.hit().getDirection());
        assertEquals(1.5, request.hit().getLocation().x());
        assertEquals(64.0, request.hit().getLocation().y());
        assertEquals(-2.5, request.hit().getLocation().z());
        assertFalse(request.hit().isInside());
        assertFalse(request.hit().isWorldBorderHit());
        assertTrue(request.fakeBlock().isEmpty());
        assertEquals(1, request.syncData().size());
        assertEquals(IntTag.valueOf(42), request.syncData().get("Answer"));
        assertEquals(List.of(Jade21BlockRequestCodec.OBJECT_NAME_PROVIDER_INDEX), request.providerIndices());
    }

    @Test
    void decodesRedstoneProviderIndexWithoutChangingProviderOrder() {
        var request = Jade21BlockRequestCodec.decode(fixtureWithProviders(1, 0), RegistryAccess.EMPTY);
        assertEquals(List.of(1, 0), request.providerIndices());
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
            writeUpstreamSyncData(output);
            output.writeVarInt(providers.length);
            for (int provider : providers) {
                output.writeVarInt(provider);
            }
            return readBytes(output);
        } finally {
            output.release();
        }
    }

    private static byte[] fixtureWithCount(int count) {
        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            writeUpstreamSyncData(output);
            output.writeVarInt(count);
            return readBytes(output);
        } finally {
            output.release();
        }
    }

    private static void writeUpstreamSyncData(RegistryFriendlyByteBuf output) {
        ByteBufCodecs.BOOL.encode(output, true);
        output.writeBlockHitResult(new BlockHitResult(
                new Vec3(1.5, 64.0, -2.5), Direction.UP, new BlockPos(1, 63, -3), false));
        ItemStack.OPTIONAL_STREAM_CODEC.encode(output, ItemStack.EMPTY);
        CompoundTag syncData = new CompoundTag();
        syncData.putInt("Answer", 42);
        ByteBufCodecs.COMPOUND_TAG.encode(output, syncData);
    }

    private static byte[] readBytes(RegistryFriendlyByteBuf output) {
        byte[] bytes = new byte[output.readableBytes()];
        output.readBytes(bytes);
        return bytes;
    }
}
