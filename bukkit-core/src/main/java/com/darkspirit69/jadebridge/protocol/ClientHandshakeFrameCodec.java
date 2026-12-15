package com.darkspirit69.jadebridge.protocol;

import java.io.ByteArrayOutputStream;
import java.util.Objects;

/**
 * JDK framing for {@code jade:client_handshake}, one UTF-8 protocol string.
 * Pinned to Jade fabric-17.2.2 {@code 06be534bd9cb9a28d308f8c9b9baf5db7b70d120}
 * {@code ClientHandshakePacket.java:13-18} and fabric-21.1.6
 * {@code b068e32393fd8239cc0cbb28def5454033dc7360} {@code ClientHandshakePacket.java:23-28}.
 */
public final class ClientHandshakeFrameCodec {
    private ClientHandshakeFrameCodec() {
    }

    public static byte[] encode(ClientHandshake packet) {
        Objects.requireNonNull(packet, "packet");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        WirePrimitives.writeUtf(output, packet.protocolVersion());
        return WirePrimitives.finish(output, "Jade client_handshake");
    }

    public static ClientHandshake decode(byte[] bytes) {
        WirePrimitives.Reader input = new WirePrimitives.Reader(bytes, "Jade client_handshake");
        String protocolVersion = input.readUtf();
        input.requireExhausted("Jade client_handshake");
        return new ClientHandshake(protocolVersion);
    }

    public record ClientHandshake(String protocolVersion) {
        public ClientHandshake {
            Objects.requireNonNull(protocolVersion, "protocolVersion");
        }
    }
}
