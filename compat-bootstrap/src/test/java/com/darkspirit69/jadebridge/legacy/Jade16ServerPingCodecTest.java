package com.darkspirit69.jadebridge.legacy;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests Jade 16.0.4's changed primitive-map server_ping_v1 format at commit 80a21e4a. */
class Jade16ServerPingCodecTest {
    private static final byte[] EMPTY_PING_FIXTURE = HexFormat.of().parseHex("00000000");
    private static final byte[] BOOLEAN_PING_FIXTURE = HexFormat.of().parseHex(
            "01096a6164653a7465737401000000");

    @Test
    void roundTripsTheEmptyLegacyPingAndPinnedBooleanFixture() {
        var empty = new Jade16ServerPingCodec.ServerPing(Map.of(), List.of(), List.of(), List.of());
        assertArrayEquals(EMPTY_PING_FIXTURE, Jade16ServerPingCodec.encode(empty));
        assertEquals(empty, Jade16ServerPingCodec.decode(EMPTY_PING_FIXTURE));

        var bool = new Jade16ServerPingCodec.ServerPing(
                Map.of("jade:test", true), List.of(), List.of(), List.of());
        assertArrayEquals(BOOLEAN_PING_FIXTURE, Jade16ServerPingCodec.encode(bool));
        assertEquals(bool, Jade16ServerPingCodec.decode(BOOLEAN_PING_FIXTURE));
    }

    @Test
    void encodesThePrototypeEntityProviderAdvertisementInStableWireOrder() {
        var ping = new Jade16ServerPingCodec.ServerPing(Map.of(), List.of(), List.of(),
                List.of("minecraft:mob_growth", "minecraft:potion_effects"));
        assertArrayEquals(HexFormat.of().parseHex(
                "00000002146d696e6563726166743a6d6f625f67726f777468186d696e6563726166743a706f74696f6e5f65666665637473"),
                Jade16ServerPingCodec.encode(ping));
    }

    @Test
    void roundTripsCompactVarintFloatStringAndProviderLists() {
        var integer = new Jade16ServerPingCodec.ServerPing(Map.of("jade:number", 300),
                List.of(0, 300), List.of("jade:block"), List.of("minecraft:mob_growth"));
        byte[] integerBytes = Jade16ServerPingCodec.encode(integer);
        assertArrayEquals(HexFormat.of().parseHex("010b6a6164653a6e756d62657202ac020200ac02010a6a6164653a626c6f636b01146d696e6563726166743a6d6f625f67726f777468"), integerBytes);
        assertEquals(integer, Jade16ServerPingCodec.decode(integerBytes));

        var small = new Jade16ServerPingCodec.ServerPing(Map.of("jade:small", 5),
                List.of(), List.of(), List.of());
        byte[] smallBytes = Jade16ServerPingCodec.encode(small);
        assertArrayEquals(HexFormat.of().parseHex("010a6a6164653a736d616c6c19000000"), smallBytes);
        assertEquals(small, Jade16ServerPingCodec.decode(smallBytes));

        var decimal = new Jade16ServerPingCodec.ServerPing(Map.of("jade:decimal", 1.5f),
                List.of(), List.of(), List.of());
        byte[] decimalBytes = Jade16ServerPingCodec.encode(decimal);
        assertArrayEquals(HexFormat.of().parseHex("010c6a6164653a646563696d616c033fc00000000000"), decimalBytes);
        assertEquals(decimal, Jade16ServerPingCodec.decode(decimalBytes));
        var wholeFloat = new Jade16ServerPingCodec.ServerPing(Map.of("jade:decimal", 1.0f),
                List.of(), List.of(), List.of());
        assertEquals(wholeFloat, Jade16ServerPingCodec.decode(Jade16ServerPingCodec.encode(wholeFloat)));

        var text = new Jade16ServerPingCodec.ServerPing(Map.of("jade:text", "ready"),
                List.of(), List.of(), List.of());
        assertEquals(text, Jade16ServerPingCodec.decode(Jade16ServerPingCodec.encode(text)));
    }

    @Test
    void rejectsBadPrimitiveTypesIdsUtf8CountsAndTrailingBytes() {
        assertThrows(IllegalArgumentException.class,
                () -> Jade16ServerPingCodec.decode(HexFormat.of().parseHex("01096a6164653a7465737405000000")));
        assertThrows(IllegalArgumentException.class,
                () -> Jade16ServerPingCodec.decode(HexFormat.of().parseHex("01096a6164653a7465737402")));
        assertThrows(IllegalArgumentException.class,
                () -> Jade16ServerPingCodec.decode(HexFormat.of().parseHex("01096a6164653a746573740401ff")));
        assertThrows(IllegalArgumentException.class,
                () -> Jade16ServerPingCodec.decode(HexFormat.of().parseHex("ffffffff0f")));
        byte[] trailing = java.util.Arrays.copyOf(EMPTY_PING_FIXTURE, EMPTY_PING_FIXTURE.length + 1);
        assertThrows(IllegalArgumentException.class, () -> Jade16ServerPingCodec.decode(trailing));
        assertThrows(IllegalArgumentException.class,
                () -> Jade16ServerPingCodec.encode(new Jade16ServerPingCodec.ServerPing(
                        Map.of("invalid id", 1), List.of(), List.of(), List.of())));
        assertThrows(IllegalArgumentException.class,
                () -> Jade16ServerPingCodec.decode(new byte[] {(byte) 0x80}));
    }
}
