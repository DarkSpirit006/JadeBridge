package com.darkspirit69.jadebridge.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HexFormat;
import org.junit.jupiter.api.Test;

class ProviderValueCodecsTest {
    private static final HexFormat HEX = HexFormat.of();

    @Test
    void matchesFriendlyByteBufVarIntBoundariesAndPairs() {
        assertHex("00", ProviderValueCodecs.varInt(0));
        assertHex("7f", ProviderValueCodecs.varInt(127));
        assertHex("8001", ProviderValueCodecs.varInt(128));
        assertHex("ac02", ProviderValueCodecs.varInt(300));
        assertHex("ffffffff07", ProviderValueCodecs.varInt(Integer.MAX_VALUE));
        assertHex("ffffffff0f", ProviderValueCodecs.varInt(-1));
        assertHex("8080808008", ProviderValueCodecs.varInt(Integer.MIN_VALUE));
        assertHex("149003", ProviderValueCodecs.varIntPair(20, 400));
    }

    @Test
    void matchesBooleanByteFloatUtfAndUnitForms() {
        assertHex("00", ProviderValueCodecs.bool(false));
        assertHex("01", ProviderValueCodecs.bool(true));
        assertHex("fe", ProviderValueCodecs.signedByte((byte) -2));
        assertHex("40800000", ProviderValueCodecs.float32(4.0F));
        assertArrayEquals(new byte[] {2, 'o', 'k'}, ProviderValueCodecs.utf("ok"));
        assertHex("02c2a7", ProviderValueCodecs.utf("§"));
        assertEquals(0, ProviderValueCodecs.unit().length);
        assertThrows(IllegalArgumentException.class, () -> ProviderValueCodecs.utf("\uD800"));
        assertThrows(IllegalArgumentException.class,
                () -> ProviderValueCodecs.utf("x".repeat(WirePrimitives.MAX_STRING_BYTES + 1)));
    }

    private static void assertHex(String expected, byte[] actual) {
        assertArrayEquals(HEX.parseHex(expected), actual,
                () -> "expected " + expected + " but got " + HEX.formatHex(actual));
    }
}
