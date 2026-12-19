package com.darkspirit69.jadebridge.adapter.mc1_21_4.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.HexFormat;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Fixtures mirror Jade 17.2.2 EntityAccessorImpl.SyncData / RequestEntityPacket at commit 99bb9b90ff8f0b26bdf026aa83fda467b1338d7b. */
class Jade17EntityRequestCodecTest {
    // Golden bytes from the pinned Jade 17.2.2 field sequence:
    // BOOL, entity VAR_INT, partIndex VAR_INT, VECTOR3F, provider count + provider index.
    private static final byte[] UPSTREAM_REQUEST_FIXTURE = HexFormat.of().parseHex(
            "012fffffffff0f3fa0000042810000c07000000100");

    @Test
    void decodesThePinnedUpstreamFieldOrderAndProviderIndex() {
        assertArrayEquals(UPSTREAM_REQUEST_FIXTURE, fixture(47, -1, 0));
        Jade17EntityRequestCodec.Request request = Jade17EntityRequestCodec.decode(
                UPSTREAM_REQUEST_FIXTURE, RegistryAccess.EMPTY);

        assertTrue(request.showDetails());
        assertEquals(47, request.entityId());
        assertEquals(-1, request.partIndex());
        assertEquals(1.25f, request.hitVector().x);
        assertEquals(64.5f, request.hitVector().y);
        assertEquals(-3.75f, request.hitVector().z);
        assertEquals(java.util.List.of(Jade17EntityRequestCodec.MOB_GROWTH_PROVIDER_INDEX),
                request.providerIndices());
    }

    @Test
    void decodesBothAdvertisedEntityProvidersInServerHandshakeOrder() {
        Jade17EntityRequestCodec.Request request = Jade17EntityRequestCodec.decode(
                fixtureWithProviders(47, -1, 0, 1), RegistryAccess.EMPTY);
        assertEquals(java.util.List.of(0, 1), request.providerIndices());
    }

    @Test
    void rejectsTruncatedTrailingUnknownDuplicateAndOversizedProviderPayloads() {
        byte[] valid = fixture(47, -1, 0);
        assertThrows(IllegalArgumentException.class,
                () -> Jade17EntityRequestCodec.decode(Arrays.copyOf(valid, 2), RegistryAccess.EMPTY));
        byte[] withTrailing = Arrays.copyOf(valid, valid.length + 1);
        assertThrows(IllegalArgumentException.class,
                () -> Jade17EntityRequestCodec.decode(withTrailing, RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade17EntityRequestCodec.decode(fixture(47, -1, 9), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade17EntityRequestCodec.decode(fixtureWithProviders(47, -1, 0, 0), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade17EntityRequestCodec.decode(fixtureWithCount(47, -1, 257), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade17EntityRequestCodec.decode(new byte[32 * 1024 + 1], RegistryAccess.EMPTY));
    }

    @Test
    void rejectsInvalidEntityIdUnsupportedPartsAndNonFiniteHitVectors() {
        assertThrows(IllegalArgumentException.class,
                () -> Jade17EntityRequestCodec.decode(fixture(-1, -1, 0), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade17EntityRequestCodec.decode(fixture(47, 0, 0), RegistryAccess.EMPTY));
        assertThrows(IllegalArgumentException.class,
                () -> Jade17EntityRequestCodec.decode(fixtureWithVector(47, -1,
                        new Vector3f(Float.NaN, 0, 0)), RegistryAccess.EMPTY));
    }

    private static byte[] fixture(int entityId, int partIndex, int providerIndex) {
        return fixtureWithProviders(entityId, partIndex, providerIndex);
    }

    private static byte[] fixtureWithProviders(int entityId, int partIndex, int... providerIndices) {
        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ByteBufCodecs.BOOL.encode(output, true);
            ByteBufCodecs.VAR_INT.encode(output, entityId);
            ByteBufCodecs.VAR_INT.encode(output, partIndex);
            ByteBufCodecs.VECTOR3F.encode(output, new Vector3f(1.25f, 64.5f, -3.75f));
            output.writeVarInt(providerIndices.length);
            for (int providerIndex : providerIndices) {
                output.writeVarInt(providerIndex);
            }
            byte[] bytes = new byte[output.readableBytes()];
            output.readBytes(bytes);
            return bytes;
        } finally {
            output.release();
        }
    }

    private static byte[] fixtureWithCount(int entityId, int partIndex, int count) {
        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ByteBufCodecs.BOOL.encode(output, true);
            ByteBufCodecs.VAR_INT.encode(output, entityId);
            ByteBufCodecs.VAR_INT.encode(output, partIndex);
            ByteBufCodecs.VECTOR3F.encode(output, new Vector3f(1, 2, 3));
            output.writeVarInt(count);
            byte[] bytes = new byte[output.readableBytes()];
            output.readBytes(bytes);
            return bytes;
        } finally {
            output.release();
        }
    }

    private static byte[] fixtureWithVector(int entityId, int partIndex, Vector3f hitVector) {
        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ByteBufCodecs.BOOL.encode(output, true);
            ByteBufCodecs.VAR_INT.encode(output, entityId);
            ByteBufCodecs.VAR_INT.encode(output, partIndex);
            ByteBufCodecs.VECTOR3F.encode(output, hitVector);
            output.writeVarInt(0);
            byte[] bytes = new byte[output.readableBytes()];
            output.readBytes(bytes);
            return bytes;
        } finally {
            output.release();
        }
    }
}
