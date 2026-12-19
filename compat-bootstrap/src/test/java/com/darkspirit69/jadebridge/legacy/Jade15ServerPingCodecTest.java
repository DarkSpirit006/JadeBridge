package com.darkspirit69.jadebridge.legacy;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

class Jade15ServerPingCodecTest {
    // Golden bytes for Jade 15.11.1 ServerPingPacket.CODEC field order/codecs:
    // UTF-8 config, VarInt block-id list, then two VarInt-counted UTF-8 ResourceLocation lists.
    private static final byte[] UPSTREAM_FIXTURE = HexFormat.of().parseHex(
            "077b2261223a317d0200ac0201106a6164653a6f626a6563745f6e616d6500");

    @Test
    void encodesTheJade15111ServerPingFixtureByteForByte() {
        var packet = new Jade15ServerPingCodec.ServerPing(
                "{\"a\":1}",
                List.of(0, 300),
                List.of("jade:object_name"),
                List.of());

        assertArrayEquals(UPSTREAM_FIXTURE, Jade15ServerPingCodec.encode(packet));
        assertEquals(packet, Jade15ServerPingCodec.decode(UPSTREAM_FIXTURE));
    }

    @Test
    void encodesAnEmptyJoinPingWithTwoEmptyProviderLists() {
        var packet = new Jade15ServerPingCodec.ServerPing("", List.of(), List.of(), List.of());
        assertArrayEquals(new byte[] {0, 0, 0, 0}, Jade15ServerPingCodec.encode(packet));
        assertEquals(packet, Jade15ServerPingCodec.decode(new byte[] {0, 0, 0, 0}));
    }

    @Test
    void advertisesTheImplementedEntityProviderAfterTheBlockProviderList() {
        var packet = new Jade15ServerPingCodec.ServerPing(
                "", List.of(), List.of("jade:object_name"),
                List.of("minecraft:mob_growth", "minecraft:potion_effects"));
        assertEquals(packet, Jade15ServerPingCodec.decode(Jade15ServerPingCodec.encode(packet)));
    }

    @Test
    void rejectsTrailingBytesMalformedUtf8AndInvalidProviderIds() {
        byte[] withTrailingByte = java.util.Arrays.copyOf(UPSTREAM_FIXTURE, UPSTREAM_FIXTURE.length + 1);
        assertThrows(IllegalArgumentException.class, () -> Jade15ServerPingCodec.decode(withTrailingByte));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15ServerPingCodec.decode(new byte[] {1, (byte) 0xFF, 0, 0, 0}));
        var invalidProviderId = new Jade15ServerPingCodec.ServerPing(
                "", List.of(), List.of("jade:bad id"), List.of());
        assertThrows(IllegalArgumentException.class, () -> Jade15ServerPingCodec.encode(invalidProviderId));
    }

    @Test
    void rejectsOversizedListsAndTruncatedVarints() {
        assertThrows(IllegalArgumentException.class,
                () -> Jade15ServerPingCodec.decode(new byte[] {0, (byte) 0x81, 0x20}));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15ServerPingCodec.decode(new byte[] {0, (byte) 0x80}));
    }
}
