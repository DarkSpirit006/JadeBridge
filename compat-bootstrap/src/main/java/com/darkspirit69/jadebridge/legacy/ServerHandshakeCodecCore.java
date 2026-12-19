package com.darkspirit69.jadebridge.legacy;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Shared implementation behind the Jade 17-21 {@code server_handshake} codecs.
 * The per-Jade-era codec classes keep only their era identity and inherit this
 * byte-identical encode/decode skeleton.
 */
abstract class ServerHandshakeCodecCore {
    public static final int MAX_STRING_BYTES = 32_767;
    public static final int MAX_BLOCKS = 4_096;
    public static final int MAX_PROVIDERS = 256;
    public static final int MAX_CONFIG_ENTRIES = 256;
    public static final int MAX_PACKET_BYTES = 32 * 1024;

    ServerHandshakeCodecCore() {
    }

    public static byte[] encode(ServerHandshake packet) {
        Objects.requireNonNull(packet, "packet");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        writeVarInt(output, packet.serverConfig().size());
        packet.serverConfig().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    writeIdentifier(output, entry.getKey());
                    writePrimitive(output, entry.getValue());
                });
        writeVarInt(output, packet.shearableBlockRegistryIds().size());
        for (int id : packet.shearableBlockRegistryIds()) {
            if (id < 0) {
                throw new IllegalArgumentException("Negative block registry id: " + id);
            }
            writeVarInt(output, id);
        }
        writeIdentifiers(output, packet.blockProviderIds());
        writeIdentifiers(output, packet.entityProviderIds());
        if (output.size() > MAX_PACKET_BYTES) {
            throw new IllegalArgumentException("Oversized Jade 16 server handshake: " + output.size());
        }
        return output.toByteArray();
    }

    public static ServerHandshake decode(byte[] bytes) {
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.length > MAX_PACKET_BYTES) {
            throw new IllegalArgumentException("Oversized Jade 16 server handshake");
        }
        Reader input = new Reader(bytes);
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
            throw new IllegalArgumentException("Trailing bytes in Jade 16 server handshake");
        }
        return new ServerHandshake(config, blocks, blockProviders, entityProviders);
    }

    private static void writeIdentifiers(ByteArrayOutputStream output, List<String> values) {
        if (values.size() > MAX_PROVIDERS) {
            throw new IllegalArgumentException("Too many Jade provider ids: " + values.size());
        }
        writeVarInt(output, values.size());
        for (String value : values) {
            writeIdentifier(output, value);
        }
    }

    private static void writeIdentifier(ByteArrayOutputStream output, String value) {
        if (value == null || !value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("Invalid resource identifier: " + value);
        }
        writeUtf(output, value);
    }

    private static void writePrimitive(ByteArrayOutputStream output, Object value) {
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

    private static void writeUtf(ByteArrayOutputStream output, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_STRING_BYTES) {
            throw new IllegalArgumentException("UTF-8 string is too large: " + bytes.length);
        }
        writeVarInt(output, bytes.length);
        output.writeBytes(bytes);
    }

    private static void writeVarInt(ByteArrayOutputStream output, int value) {
        while ((value & ~0x7F) != 0) {
            output.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        output.write(value);
    }

    public record ServerHandshake(
            Map<String, Object> serverConfig,
            List<Integer> shearableBlockRegistryIds,
            List<String> blockProviderIds,
            List<String> entityProviderIds) {
        public ServerHandshake {
            serverConfig = Map.copyOf(serverConfig);
            shearableBlockRegistryIds = List.copyOf(shearableBlockRegistryIds);
            blockProviderIds = List.copyOf(blockProviderIds);
            entityProviderIds = List.copyOf(entityProviderIds);
            if (serverConfig.size() > MAX_CONFIG_ENTRIES || shearableBlockRegistryIds.size() > MAX_BLOCKS
                    || blockProviderIds.size() > MAX_PROVIDERS || entityProviderIds.size() > MAX_PROVIDERS) {
                throw new IllegalArgumentException("Jade 16 server handshake exceeds a collection bound");
            }
        }
    }

    private static final class Reader {
        private final byte[] bytes;
        private int cursor;

        private Reader(byte[] bytes) {
            this.bytes = bytes;
        }

        private int readCount(int maximum, String label) {
            int count = readVarInt();
            if (count < 0 || count > maximum) {
                throw new IllegalArgumentException("Invalid " + label + " count: " + count);
            }
            return count;
        }

        private List<String> readIdentifiers(String label) {
            int count = readCount(MAX_PROVIDERS, label);
            List<String> result = new java.util.ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                result.add(readIdentifier());
            }
            return List.copyOf(result);
        }

        private String readIdentifier() {
            String value = readUtf();
            if (!value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IllegalArgumentException("Invalid resource identifier: " + value);
            }
            return value;
        }

        private Object readPrimitive() {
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

        private float readFloat() {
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

        private String readUtf() {
            int length = readVarInt();
            if (length < 0 || length > MAX_STRING_BYTES || length > bytes.length - cursor) {
                throw new IllegalArgumentException("Invalid UTF-8 byte length: " + length);
            }
            try {
                String value = StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes, cursor, length)).toString();
                cursor += length;
                return value;
            } catch (CharacterCodingException e) {
                throw new IllegalArgumentException("Malformed UTF-8 string", e);
            }
        }

        private int readVarInt() {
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

        private int readUnsignedByte() {
            if (cursor >= bytes.length) {
                throw new IllegalArgumentException("Truncated Jade server handshake");
            }
            return bytes[cursor++] & 0xFF;
        }

        private boolean exhausted() {
            return cursor == bytes.length;
        }
    }
}
