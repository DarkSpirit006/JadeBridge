package com.darkspirit69.jadebridge.protocol;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/** JDK-only provider stream values matching Jade's primitive {@code ByteBufCodecs} forms. */
public final class ProviderValueCodecs {
    private ProviderValueCodecs() {
    }

    public static byte[] varInt(int value) {
        ByteArrayOutputStream output = new ByteArrayOutputStream(5);
        WirePrimitives.writeVarInt(output, value);
        return output.toByteArray();
    }

    public static byte[] varIntPair(int first, int second) {
        ByteArrayOutputStream output = new ByteArrayOutputStream(10);
        WirePrimitives.writeVarInt(output, first);
        WirePrimitives.writeVarInt(output, second);
        return output.toByteArray();
    }

    public static byte[] signedByte(byte value) {
        return new byte[] {value};
    }

    public static byte[] bool(boolean value) {
        return new byte[] {(byte) (value ? 1 : 0)};
    }

    /** {@code ByteBufCodecs.FLOAT} is a four-byte big-endian IEEE-754 value. */
    public static byte[] float32(float value) {
        return ByteBuffer.allocate(Float.BYTES).putFloat(value).array();
    }

    public static byte[] utf(String value) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        WirePrimitives.writeUtf(output, value);
        return WirePrimitives.finish(output, "provider UTF value");
    }

    /** {@code Unit.STREAM_CODEC} consumes and emits no bytes. */
    public static byte[] unit() {
        return new byte[0];
    }
}
