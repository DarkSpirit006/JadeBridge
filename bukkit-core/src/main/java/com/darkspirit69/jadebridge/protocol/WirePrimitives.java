package com.darkspirit69.jadebridge.protocol;

import com.darkspirit69.jadebridge.ResourceId;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Bounded JDK-only VarInt and UTF-8 primitives matching FriendlyByteBuf's wire forms. */
public final class WirePrimitives {
    static final int MAX_PACKET_BYTES = 32 * 1024;
    static final int MAX_STRING_BYTES = 32_767;
    static final int MAX_BLOCKS = 4_096;
    static final int MAX_PROVIDERS = 256;
    static final int MAX_CONFIG_ENTRIES = 256;

    private WirePrimitives() {
    }

    static void writeVarInt(ByteArrayOutputStream output, int value) {
        while ((value & ~0x7F) != 0) {
            output.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        output.write(value);
    }

    static void writeUtf(ByteArrayOutputStream output, String value) {
        Objects.requireNonNull(value, "value");
        final byte[] bytes;
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(value));
            bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("Malformed UTF-16 string", e);
        }
        if (bytes.length > MAX_STRING_BYTES) {
            throw new IllegalArgumentException("UTF-8 string exceeds " + MAX_STRING_BYTES + " bytes");
        }
        writeVarInt(output, bytes.length);
        output.writeBytes(bytes);
    }

    static byte[] finish(ByteArrayOutputStream output, String packetName) {
        if (output.size() > MAX_PACKET_BYTES) {
            throw new IllegalArgumentException("Oversized " + packetName + ": " + output.size());
        }
        return output.toByteArray();
    }

    static void writeBlockIds(ByteArrayOutputStream output, List<Integer> ids) {
        if (ids.size() > MAX_BLOCKS) {
            throw new IllegalArgumentException("Too many shearable block IDs");
        }
        writeVarInt(output, ids.size());
        for (int id : ids) {
            if (id < 0) {
                throw new IllegalArgumentException("Negative block registry ID: " + id);
            }
            writeVarInt(output, id);
        }
    }

    static List<Integer> readBlockIds(Reader input) {
        int count = input.readCount(MAX_BLOCKS, "shearable block");
        List<Integer> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int id = input.readVarInt();
            if (id < 0) {
                throw new IllegalArgumentException("Negative block registry ID at index " + i);
            }
            ids.add(id);
        }
        return List.copyOf(ids);
    }

    static void writeIds(ByteArrayOutputStream output, List<ResourceId> ids) {
        if (ids.size() > MAX_PROVIDERS) {
            throw new IllegalArgumentException("Too many provider IDs");
        }
        writeVarInt(output, ids.size());
        for (ResourceId id : ids) {
            writeUtf(output, id.toString());
        }
    }

    static List<ResourceId> readIds(Reader input, String label) {
        int count = input.readCount(MAX_PROVIDERS, label);
        List<ResourceId> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(ResourceId.parse(input.readUtf()));
        }
        return List.copyOf(ids);
    }

    /**
     * Validates and decodes one length-prefixed UTF-8 string at {@code cursor} without
     * advancing it; the caller advances by the decoded length. Shared with the legacy
     * ping/handshake reader in compat-bootstrap.
     */
    public static String decodeUtf8(byte[] bytes, int cursor, int length) {
        if (length < 0 || length > MAX_STRING_BYTES || length > bytes.length - cursor) {
            throw new IllegalArgumentException("Invalid UTF-8 byte length: " + length);
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, cursor, length)).toString();
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("Malformed UTF-8 string", e);
        }
    }

    static final class Reader {
        private final byte[] bytes;
        private int cursor;

        Reader(byte[] bytes, String packetName) {
            Objects.requireNonNull(bytes, "bytes");
            if (bytes.length > MAX_PACKET_BYTES) {
                throw new IllegalArgumentException("Oversized " + packetName + ": " + bytes.length);
            }
            this.bytes = bytes;
        }

        int readVarInt() {
            int result = 0;
            for (int shift = 0; shift < 35; shift += 7) {
                if (cursor >= bytes.length) {
                    throw new IllegalArgumentException("Truncated VarInt");
                }
                int current = bytes[cursor++] & 0xFF;
                result |= (current & 0x7F) << shift;
                if ((current & 0x80) == 0) {
                    return result;
                }
            }
            throw new IllegalArgumentException("VarInt exceeds five bytes");
        }

        int readCount(int maximum, String label) {
            int count = readVarInt();
            if (count < 0 || count > maximum) {
                throw new IllegalArgumentException("Invalid " + label + " count: " + count);
            }
            return count;
        }

        byte readByte() {
            if (cursor >= bytes.length) {
                throw new IllegalArgumentException("Truncated byte");
            }
            return bytes[cursor++];
        }

        float readFloat() {
            if (bytes.length - cursor < Float.BYTES) {
                throw new IllegalArgumentException("Truncated float");
            }
            float value = ByteBuffer.wrap(bytes, cursor, Float.BYTES).getFloat();
            cursor += Float.BYTES;
            return value;
        }

        String readUtf() {
            int length = readVarInt();
            String value = decodeUtf8(bytes, cursor, length);
            cursor += length;
            return value;
        }

        void requireExhausted(String packetName) {
            if (cursor != bytes.length) {
                throw new IllegalArgumentException("Trailing bytes in " + packetName);
            }
        }
    }
}
