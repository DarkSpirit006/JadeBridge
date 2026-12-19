package com.darkspirit69.jadebridge.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HexFormat;
import org.junit.jupiter.api.Test;

class ClientHandshakeFrameCodecTest {
    @Test
    void protocolNineMatchesHandConstructedUtf8GoldenBytes() {
        // FriendlyByteBuf/ByteBufCodecs.STRING_UTF8: VarInt byte length 1, then ASCII '9'.
        byte[] golden = HexFormat.of().parseHex("0139");

        assertArrayEquals(golden,
                ClientHandshakeFrameCodec.encode(new ClientHandshakeFrameCodec.ClientHandshake("9")));
        assertEquals("9", ClientHandshakeFrameCodec.decode(golden).protocolVersion());
    }

    @Test
    void emptyStringHasOneZeroLengthByteButTruncationAndTrailingBytesFail() {
        assertArrayEquals(new byte[] {0},
                ClientHandshakeFrameCodec.encode(new ClientHandshakeFrameCodec.ClientHandshake("")));
        assertEquals("", ClientHandshakeFrameCodec.decode(new byte[] {0}).protocolVersion());
        assertThrows(IllegalArgumentException.class, () -> ClientHandshakeFrameCodec.decode(new byte[0]));
        assertThrows(IllegalArgumentException.class,
                () -> ClientHandshakeFrameCodec.decode(HexFormat.of().parseHex("013900")));
        assertThrows(IllegalArgumentException.class,
                () -> ClientHandshakeFrameCodec.decode(HexFormat.of().parseHex("02c328")));
        assertThrows(IllegalArgumentException.class,
                () -> ClientHandshakeFrameCodec.decode(HexFormat.of().parseHex("808080808000")));
    }
}
