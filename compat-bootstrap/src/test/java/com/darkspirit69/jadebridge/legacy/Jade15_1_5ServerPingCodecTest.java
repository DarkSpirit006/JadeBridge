package com.darkspirit69.jadebridge.legacy;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

class Jade15_1_5ServerPingCodecTest {
    @Test
    void encodesThePinnedJade1515TwoFieldLayout() {
        var empty = new Jade15_1_5ServerPingCodec.ServerPing("", List.of());
        byte[] emptyFixture = HexFormat.of().parseHex("0000");
        assertArrayEquals(emptyFixture, Jade15_1_5ServerPingCodec.encode(empty));
        assertEquals(empty, Jade15_1_5ServerPingCodec.decode(emptyFixture));

        var configured = new Jade15_1_5ServerPingCodec.ServerPing("{}", List.of(0, 300));
        byte[] fixture = HexFormat.of().parseHex("027b7d0200ac02");
        assertArrayEquals(fixture, Jade15_1_5ServerPingCodec.encode(configured));
        assertEquals(configured, Jade15_1_5ServerPingCodec.decode(fixture));
    }

    @Test
    void rejectsTruncatedMalformedOversizedAndTrailingInput() {
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5ServerPingCodec.decode(HexFormat.of().parseHex("80")));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5ServerPingCodec.decode(HexFormat.of().parseHex("0100")));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5ServerPingCodec.decode(HexFormat.of().parseHex("000001")));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5ServerPingCodec.decode(HexFormat.of().parseHex("000000")));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5ServerPingCodec.encode(new Jade15_1_5ServerPingCodec.ServerPing("", List.of(-1))));
        assertThrows(IllegalArgumentException.class,
                () -> Jade15_1_5ServerPingCodec.encode(new Jade15_1_5ServerPingCodec.ServerPing("x".repeat(16_385), List.of())));
    }
}
