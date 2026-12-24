package com.darkspirit69.jadebridge.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ServerHandshakeFrameCodecTest {
    /**
     * Hand-constructed from ServerHandshakePacket field order and JadeCodecs tags:
     * config [jade:test=true, minecraft:limit=4 (tag 0x18), jade:text="ok"],
     * shearable [0,300], blocks [jade:object_name], entities [minecraft:mob_growth].
     */
    private static final byte[] UPSTREAM_GOLDEN = HexFormat.of().parseHex(
            "03096a6164653a7465737401"
                    + "0f6d696e6563726166743a6c696d697418"
                    + "096a6164653a7465787404026f6b"
                    + "0200ac02"
                    + "01106a6164653a6f626a6563745f6e616d65"
                    + "01146d696e6563726166743a6d6f625f67726f777468");

    @Test
    void decodesLiteralUpstreamGoldenAndAssertsEveryField() {
        ServerHandshakeFrameCodec.ServerHandshake decoded = ServerHandshakeFrameCodec.decode(UPSTREAM_GOLDEN);

        assertEquals(3, decoded.serverConfig().size());
        assertEquals(Boolean.TRUE, decoded.serverConfig().get(ResourceId.parse("jade:test")));
        assertEquals(4, decoded.serverConfig().get(ResourceId.parse("minecraft:limit")));
        assertEquals("ok", decoded.serverConfig().get(ResourceId.parse("jade:text")));
        assertEquals(List.of(ResourceId.parse("jade:test"), ResourceId.parse("minecraft:limit"),
                        ResourceId.parse("jade:text")),
                List.copyOf(decoded.serverConfig().keySet()));
        assertEquals(List.of(0, 300), decoded.shearableBlockRegistryIds());
        assertEquals(List.of(ResourceId.parse("jade:object_name")), decoded.blockProviderIds());
        assertEquals(List.of(ResourceId.parse("minecraft:mob_growth")), decoded.entityProviderIds());
    }

    @Test
    void encodesTheSameGoldenByteForByteWithoutUsingDecoderOutput() {
        Map<ResourceId, Object> config = new LinkedHashMap<>();
        config.put(ResourceId.parse("jade:test"), true);
        config.put(ResourceId.parse("minecraft:limit"), 4);
        config.put(ResourceId.parse("jade:text"), "ok");
        var packet = new ServerHandshakeFrameCodec.ServerHandshake(
                config,
                List.of(0, 300),
                List.of(ResourceId.parse("jade:object_name")),
                List.of(ResourceId.parse("minecraft:mob_growth")));

        assertEquals(87, UPSTREAM_GOLDEN.length);
        assertArrayEquals(UPSTREAM_GOLDEN, ServerHandshakeFrameCodec.encode(packet));
        assertArrayEquals(HexFormat.of().parseHex("00000000"), ServerHandshakeFrameCodec.encode(
                new ServerHandshakeFrameCodec.ServerHandshake(Map.of(), List.of(), List.of(), List.of())));
    }

    @Test
    void fullPrimitiveDecodeGrammarIsBoundedWhileAmbiguousNumericEncodingFailsClosed() {
        var taggedVarInt = HexFormat.of().parseHex("010b6a6164653a6e756d62657202ac02000000");
        assertEquals(300, ServerHandshakeFrameCodec.decode(taggedVarInt).serverConfig()
                .get(ResourceId.parse("jade:number")));
        var taggedFloat = HexFormat.of().parseHex("010c6a6164653a646563696d616c033fc00000000000");
        assertEquals(1.5f, ServerHandshakeFrameCodec.decode(taggedFloat).serverConfig()
                .get(ResourceId.parse("jade:decimal")));

        for (Object deferredNumber : List.of(300, -1, 1.5f)) {
            var packet = new ServerHandshakeFrameCodec.ServerHandshake(
                    Map.of(ResourceId.parse("jade:number"), deferredNumber), List.of(), List.of(), List.of());
            assertThrows(IllegalArgumentException.class, () -> ServerHandshakeFrameCodec.encode(packet));
        }
    }

    @Test
    void rejectsUnknownTagsDuplicateKeysInvalidIdsMalformedUtf8AndTrailingBytes() {
        byte[] trailing = Arrays.copyOf(UPSTREAM_GOLDEN, UPSTREAM_GOLDEN.length + 1);
        assertThrows(IllegalArgumentException.class, () -> ServerHandshakeFrameCodec.decode(trailing));
        assertThrows(IllegalArgumentException.class, () -> ServerHandshakeFrameCodec.decode(
                HexFormat.of().parseHex("01096a6164653a7465737405000000")));
        assertThrows(IllegalArgumentException.class, () -> ServerHandshakeFrameCodec.decode(
                HexFormat.of().parseHex("02096a6164653a7465737401096a6164653a7465737400000000")));
        assertThrows(IllegalArgumentException.class, () -> ServerHandshakeFrameCodec.decode(
                HexFormat.of().parseHex("01074261645f4b455900000000")));
        assertThrows(IllegalArgumentException.class, () -> ServerHandshakeFrameCodec.decode(
                HexFormat.of().parseHex("0101ff00000000")));
        assertThrows(IllegalArgumentException.class, () -> ServerHandshakeFrameCodec.decode(
                HexFormat.of().parseHex("ffffffff0f")));
    }
}
