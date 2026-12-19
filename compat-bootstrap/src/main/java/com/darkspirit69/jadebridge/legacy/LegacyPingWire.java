package com.darkspirit69.jadebridge.legacy;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Package-private wire primitives shared by the Jade 15/16 server-ping codec and the
 * Jade 16.0.4 handshake codec: provider/primitive writers, the bounded reader, and the
 * common ping/handshake payload reader. Bodies are the original per-class
 * implementations, moved verbatim; the two packet kinds differ only in their
 * {@code kind} message suffix.
 */
final class LegacyPingWire {
    static final int MAX_STRING_BYTES = 32_767;
    static final int MAX_BLOCKS = 4_096;
    static final int MAX_PROVIDERS = 256;
    static final int MAX_CONFIG_ENTRIES = 256;

    private LegacyPingWire() {
    }

    record DecodedPacket(
            Map<String, Object> config,
            List<Integer> blocks,
            List<String> blockProviders,
            List<String> entityProviders) {
    }

    static DecodedPacket readPacket(byte[] bytes, String kind) {
        Reader input = new Reader(bytes, kind);
        int configCount = input.readCount(MAX_CONFIG_ENTRIES, "config entry");
        Map<String, Object> config = new LinkedHashMap<>(configCount);
        for (int i = 0; i < configCount; i++) {
            String key = input.readIdentifier();
            if (config.putIfAbsent(key, input.readPrimitive()) != null) {
                throw new IllegalArgumentException("Duplicate Jade config key: " + key);
            }
        }
        int blockCount = input.readCount(MAX_BLOCKS, "shearable block");
        List<Integer> blocks = new java.util.ArrayList<>(blockCount);
        for (int i = 0; i < blockCount; i++) {
            int id = input.readVarInt();
            if (id < 0) {
                throw new IllegalArgumentException("Negative block registry id at index " + i);
            }
            blocks.add(id);
        }
        List<String> blockProviders = input.readIdentifiers("block provider");
        List<String> entityProviders = input.readIdentifiers("entity provider");
        if (!input.exhausted()) {
            throw new IllegalArgumentException("Trailing bytes in Jade 16 server " + kind);
        }
        return new DecodedPacket(config, blocks, blockProviders, entityProviders);
    }

    static void writeIdentifiers(ByteArrayOutputStream output, List<String> values) {
        if (values.size() > MAX_PROVIDERS) {
            throw new IllegalArgumentException("Too many Jade provider ids: " + values.size());
        }
        writeVarInt(output, values.size());
        for (String value : values) {
            writeIdentifier(output, value);
        }
    }

    static void writeIdentifier(ByteArrayOutputStream output, String value) {
        if (value == null || !value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("Invalid resource identifier: " + value);
        }
        writeUtf(output, value);
    }

    static void writePrimitive(ByteArrayOutputStream output, Object value) {
        if (value instanceof Boolean bool) {
            output.write(bool ? 1 : 0);
        } else if (value instanceof Float numberValue) {
            float number = numberValue;
            if (!Float.isFinite(number)) {
                throw new IllegalArgumentException("Non-finite Jade config number");
            }
            output.write(3);
            output.writeBytes(ByteBuffer.allocate(Float.BYTES).putFloat(number).array());
        } else if (value instanceof Integer integerValue) {
            int integer = integerValue;
            if (integer >= 0 && integer <= 235) {
                output.write(integer + 20);
            } else {
                output.write(2);
                writeVarInt(output, integer);
            }
        } else if (value instanceof String text) {
            output.write(4);
            writeUtf(output, text);
        } else {
            throw new IllegalArgumentException("Unsupported Jade 16 config primitive: "
                    + (value == null ? "null" : value.getClass().getName()));
        }
    }

    static void writeUtf(ByteArrayOutputStream output, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_STRING_BYTES) {
            throw new IllegalArgumentException("UTF-8 string is too large: " + bytes.length);
        }
        writeVarInt(output, bytes.length);
        output.writeBytes(bytes);
    }

    static void writeVarInt(ByteArrayOutputStream output, int value) {
        while ((value & ~0x7F) != 0) {
            output.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        output.write(value);
    }

    static class Reader {
        final byte[] bytes;
        int cursor;
        private final String kind;

        Reader(byte[] bytes, String kind) {
            this.bytes = bytes;
            this.kind = kind;
        }

        int readCount(int maximum, String label) {
            int count = readVarInt();
            if (count < 0 || count > maximum) {
                throw new IllegalArgumentException("Invalid " + label + " count: " + count);
            }
            return count;
        }

        List<String> readIdentifiers(String label) {
            int count = readCount(MAX_PROVIDERS, label);
            List<String> result = new java.util.ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                result.add(readIdentifier());
            }
            return List.copyOf(result);
        }

        String readIdentifier() {
            String value = readUtf();
            if (!value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IllegalArgumentException("Invalid resource identifier: " + value);
            }
            return value;
        }

        Object readPrimitive() {
            int type = readUnsignedByte();
            return switch (type) {
                case 0 -> Boolean.FALSE;
                case 1 -> Boolean.TRUE;
                case 2 -> readVarInt();
                case 3 -> readFloat();
                case 4 -> readUtf();
                default -> {
                    if (type > 20) {
                        yield type - 20;
                    }
                    throw new IllegalArgumentException("Unknown Jade primitive type: " + type);
                }
            };
        }

        float readFloat() {
            if (bytes.length - cursor < Float.BYTES) {
                throw new IllegalArgumentException("Truncated Jade config float");
            }
            float value = ByteBuffer.wrap(bytes, cursor, Float.BYTES).getFloat();
            cursor += Float.BYTES;
            if (!Float.isFinite(value)) {
                throw new IllegalArgumentException("Non-finite Jade config float");
            }
            return value;
        }

        String readUtf() {
            int length = readVarInt();
            String value = com.darkspirit69.jadebridge.protocol.WirePrimitives.decodeUtf8(bytes, cursor, length);
            cursor += length;
            return value;
        }

        int readVarInt() {
            int result = 0;
            for (int position = 0; position < 35; position += 7) {
                int current = readUnsignedByte();
                result |= (current & 0x7F) << position;
                if ((current & 0x80) == 0) {
                    return result;
                }
            }
            throw new IllegalArgumentException("VarInt exceeds five bytes");
        }

        int readUnsignedByte() {
            if (cursor >= bytes.length) {
                throw new IllegalArgumentException("Truncated Jade server " + kind);
            }
            return bytes[cursor++] & 0xFF;
        }

        boolean exhausted() {
            return cursor == bytes.length;
        }
    }
}
