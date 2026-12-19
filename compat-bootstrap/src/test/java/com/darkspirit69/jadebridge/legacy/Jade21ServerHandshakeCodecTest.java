package com.darkspirit69.jadebridge.legacy;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests Jade 21.x's changed primitive-map server_handshake format at commit 31563859c116507babfe2824fe34979a597cab5b. */
class Jade21ServerHandshakeCodecTest {
    private static final byte[] EMPTY_HANDSHAKE_FIXTURE = HexFormat.of().parseHex("00000000");
    private static final byte[] BOOLEAN_HANDSHAKE_FIXTURE = HexFormat.of().parseHex(
            "01096a6164653a7465737401000000");

    @Test
    void roundTripsTheEmptyServerHandshakeAndPinnedBooleanFixture() {
        var empty = new Jade21ServerHandshakeCodec.ServerHandshake(Map.of(), List.of(), List.of(), List.of());
        assertArrayEquals(EMPTY_HANDSHAKE_FIXTURE, Jade21ServerHandshakeCodec.encode(empty));
        assertEquals(empty, Jade21ServerHandshakeCodec.decode(EMPTY_HANDSHAKE_FIXTURE));

        var bool = new Jade21ServerHandshakeCodec.ServerHandshake(
                Map.of("jade:test", true), List.of(), List.of(), List.of());
        assertArrayEquals(BOOLEAN_HANDSHAKE_FIXTURE, Jade21ServerHandshakeCodec.encode(bool));
        assertEquals(bool, Jade21ServerHandshakeCodec.decode(BOOLEAN_HANDSHAKE_FIXTURE));
    }

    @Test
    void encodesThePrototypeEntityProviderAdvertisementInStableWireOrder() {
        var ping = new Jade21ServerHandshakeCodec.ServerHandshake(Map.of(), List.of(), List.of(),
                List.of("minecraft:mob_growth", "minecraft:potion_effects"));
        assertArrayEquals(HexFormat.of().parseHex(
                "00000002146d696e6563726166743a6d6f625f67726f777468186d696e6563726166743a706f74696f6e5f65666665637473"),
                Jade21ServerHandshakeCodec.encode(ping));
    }

    @Test
    void roundTripsCompactVarintFloatStringAndProviderLists() {
        var integer = new Jade21ServerHandshakeCodec.ServerHandshake(Map.of("jade:number", 300),
                List.of(0, 300), List.of("jade:block"), List.of("minecraft:mob_growth"));
        byte[] integerBytes = Jade21ServerHandshakeCodec.encode(integer);
        assertArrayEquals(HexFormat.of().parseHex("010b6a6164653a6e756d62657202ac020200ac02010a6a6164653a626c6f636b01146d696e6563726166743a6d6f625f67726f777468"), integerBytes);
        assertEquals(integer, Jade21ServerHandshakeCodec.decode(integerBytes));

        var small = new Jade21ServerHandshakeCodec.ServerHandshake(Map.of("jade:small", 5),
                List.of(), List.of(), List.of());
        byte[] smallBytes = Jade21ServerHandshakeCodec.encode(small);
        assertArrayEquals(HexFormat.of().parseHex("010a6a6164653a736d616c6c19000000"), smallBytes);
        assertEquals(small, Jade21ServerHandshakeCodec.decode(smallBytes));

        var decimal = new Jade21ServerHandshakeCodec.ServerHandshake(Map.of("jade:decimal", 1.5f),
                List.of(), List.of(), List.of());
        byte[] decimalBytes = Jade21ServerHandshakeCodec.encode(decimal);
        assertArrayEquals(HexFormat.of().parseHex("010c6a6164653a646563696d616c033fc00000000000"), decimalBytes);
        assertEquals(decimal, Jade21ServerHandshakeCodec.decode(decimalBytes));
        var wholeFloat = new Jade21ServerHandshakeCodec.ServerHandshake(Map.of("jade:decimal", 1.0f),
                List.of(), List.of(), List.of());
        assertEquals(wholeFloat, Jade21ServerHandshakeCodec.decode(Jade21ServerHandshakeCodec.encode(wholeFloat)));

        var text = new Jade21ServerHandshakeCodec.ServerHandshake(Map.of("jade:text", "ready"),
                List.of(), List.of(), List.of());
        assertEquals(text, Jade21ServerHandshakeCodec.decode(Jade21ServerHandshakeCodec.encode(text)));
    }

    @Test
    void rejectsBadPrimitiveTypesIdsUtf8CountsAndTrailingBytes() {
        assertThrows(IllegalArgumentException.class,
                () -> Jade21ServerHandshakeCodec.decode(HexFormat.of().parseHex("01096a6164653a7465737405000000")));
        assertThrows(IllegalArgumentException.class,
                () -> Jade21ServerHandshakeCodec.decode(HexFormat.of().parseHex("01096a6164653a7465737402")));
        assertThrows(IllegalArgumentException.class,
                () -> Jade21ServerHandshakeCodec.decode(HexFormat.of().parseHex("01096a6164653a746573740401ff")));
        assertThrows(IllegalArgumentException.class,
                () -> Jade21ServerHandshakeCodec.decode(HexFormat.of().parseHex("ffffffff0f")));
        byte[] trailing = java.util.Arrays.copyOf(EMPTY_HANDSHAKE_FIXTURE, EMPTY_HANDSHAKE_FIXTURE.length + 1);
        assertThrows(IllegalArgumentException.class, () -> Jade21ServerHandshakeCodec.decode(trailing));
        assertThrows(IllegalArgumentException.class,
                () -> Jade21ServerHandshakeCodec.encode(new Jade21ServerHandshakeCodec.ServerHandshake(
                        Map.of("invalid id", 1), List.of(), List.of(), List.of())));
        assertThrows(IllegalArgumentException.class,
                () -> Jade21ServerHandshakeCodec.decode(new byte[] {(byte) 0x80}));
    }
}
