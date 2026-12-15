package com.darkspirit69.jadebridge.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MapConfigServerPingFrameCodecTest {
    // Jade 16.0.4: [jade:enabled=true, minecraft:limit=7], block IDs [1],
    // block providers [jade:object_name], entity providers [].
    private static final byte[] JADE_16_0_4_GOLDEN = HexFormat.of().parseHex(
            "020c6a6164653a656e61626c6564010f6d696e6563726166743a6c696d69741b"
                    + "010101106a6164653a6f626a6563745f6e616d6500");

    @Test
    void literalMapConfigPingGoldenDecodesEveryFieldAndEncodesExactly() {
        var decoded = MapConfigServerPingFrameCodec.decode(JADE_16_0_4_GOLDEN);
        assertEquals(Boolean.TRUE, decoded.serverConfig().get(ResourceId.parse("jade:enabled")));
        assertEquals(7, decoded.serverConfig().get(ResourceId.parse("minecraft:limit")));
        assertEquals(List.of(1), decoded.shearableBlockRegistryIds());
        assertEquals(List.of(ResourceId.parse("jade:object_name")), decoded.blockProviderIds());
        assertTrue(decoded.entityProviderIds().isEmpty());

        Map<ResourceId, Object> config = new LinkedHashMap<>();
        config.put(ResourceId.parse("jade:enabled"), true);
        config.put(ResourceId.parse("minecraft:limit"), 7);
        assertArrayEquals(JADE_16_0_4_GOLDEN, MapConfigServerPingFrameCodec.encode(
                new MapConfigServerPingFrameCodec.ServerPing(config, List.of(1),
                        List.of(ResourceId.parse("jade:object_name")), List.of())));
    }

    @Test
    void trailingAndDeferredNumericCasesRemainRejectedOnThePingChannel() {
        assertThrows(IllegalArgumentException.class, () -> MapConfigServerPingFrameCodec.decode(
                Arrays.copyOf(JADE_16_0_4_GOLDEN, JADE_16_0_4_GOLDEN.length + 1)));
        assertThrows(IllegalArgumentException.class, () -> MapConfigServerPingFrameCodec.encode(
                new MapConfigServerPingFrameCodec.ServerPing(
                        Map.of(ResourceId.parse("jade:number"), 300), List.of(), List.of(), List.of())));
    }
}
