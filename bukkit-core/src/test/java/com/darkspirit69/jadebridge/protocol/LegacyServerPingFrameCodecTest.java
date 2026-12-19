package com.darkspirit69.jadebridge.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

class LegacyServerPingFrameCodecTest {
    // Jade 15.1.5: UTF("{}", 2 bytes), VarInt count 2, registry IDs 0 and 300 (ac02).
    private static final byte[] JADE_15_1_5_GOLDEN = HexFormat.of().parseHex("027b7d0200ac02");
    // Jade 15.11.1: UTF({"a":1}), [0,300], [jade:object_name], then empty entity list.
    private static final byte[] JADE_15_11_1_GOLDEN = HexFormat.of().parseHex(
            "077b2261223a317d0200ac0201106a6164653a6f626a6563745f6e616d6500");

    @Test
    void jade1515LiteralGoldenDecodesEveryFieldAndReencodesExactly() {
        LegacyServerPingFrameCodec.ServerPing decoded = LegacyServerPingFrameCodec.decode(
                LegacyServerPingFrameCodec.Layout.JADE_15_1_5, JADE_15_1_5_GOLDEN);

        assertEquals("{}", decoded.serverConfigJson());
        assertEquals(List.of(0, 300), decoded.shearableBlockRegistryIds());
        assertTrue(decoded.blockProviderIds().isEmpty());
        assertTrue(decoded.entityProviderIds().isEmpty());
        assertArrayEquals(JADE_15_1_5_GOLDEN,
                LegacyServerPingFrameCodec.encode(LegacyServerPingFrameCodec.Layout.JADE_15_1_5, decoded));
    }

    @Test
    void jade15111LiteralGoldenDecodesEveryFieldAndReencodesExactly() {
        LegacyServerPingFrameCodec.ServerPing decoded = LegacyServerPingFrameCodec.decode(
                LegacyServerPingFrameCodec.Layout.JADE_15_11_1, JADE_15_11_1_GOLDEN);

        assertEquals("{\"a\":1}", decoded.serverConfigJson());
        assertEquals(List.of(0, 300), decoded.shearableBlockRegistryIds());
        assertEquals(List.of(ResourceId.parse("jade:object_name")), decoded.blockProviderIds());
        assertTrue(decoded.entityProviderIds().isEmpty());
        assertArrayEquals(JADE_15_11_1_GOLDEN,
                LegacyServerPingFrameCodec.encode(LegacyServerPingFrameCodec.Layout.JADE_15_11_1, decoded));
    }

    @Test
    void rejectsWrongEraFieldsMalformedUtf8BoundsAndTrailingBytes() {
        var withProviders = new LegacyServerPingFrameCodec.ServerPing(
                "", List.of(), List.of(ResourceId.parse("jade:test")), List.of());
        assertThrows(IllegalArgumentException.class,
                () -> LegacyServerPingFrameCodec.encode(LegacyServerPingFrameCodec.Layout.JADE_15_1_5, withProviders));
        assertThrows(IllegalArgumentException.class, () -> LegacyServerPingFrameCodec.decode(
                LegacyServerPingFrameCodec.Layout.JADE_15_1_5,
                Arrays.copyOf(JADE_15_1_5_GOLDEN, JADE_15_1_5_GOLDEN.length + 1)));
        assertThrows(IllegalArgumentException.class, () -> LegacyServerPingFrameCodec.decode(
                LegacyServerPingFrameCodec.Layout.JADE_15_11_1, HexFormat.of().parseHex("01ff000000")));
        assertThrows(IllegalArgumentException.class, () -> LegacyServerPingFrameCodec.decode(
                LegacyServerPingFrameCodec.Layout.JADE_15_11_1, HexFormat.of().parseHex("0081200000")));
        assertThrows(IllegalArgumentException.class, () -> LegacyServerPingFrameCodec.decode(
                LegacyServerPingFrameCodec.Layout.JADE_15_11_1, JADE_15_1_5_GOLDEN));
    }
}
