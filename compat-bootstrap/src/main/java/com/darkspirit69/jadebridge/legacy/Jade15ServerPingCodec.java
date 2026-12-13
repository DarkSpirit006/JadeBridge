package com.darkspirit69.jadebridge.legacy;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/**
 * Java-only codec for Jade 15.11.1's {@code jade:server_ping_v1} payload.
 * Field order and element codecs mirror Jade's ServerPingPacket.CODEC:
 * UTF-8 config string, registry block-id list, block-provider id list, entity-provider id list.
 * The runtime adapter supplies registry ids from that exact server's block registry.
 */
public final class Jade15ServerPingCodec {
    public static final int MAX_STRING_BYTES = 32_767;
    public static final int MAX_BLOCKS = 4_096;
    public static final int MAX_PROVIDERS = 256;

    private Jade15ServerPingCodec() {
    }

    public static byte[] encode(ServerPing payload) {
        Objects.requireNonNull(payload, "payload");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        writeUtf(output, payload.serverConfig());
        writeVarInt(output, payload.shearableBlockRegistryIds().size());
        for (int id : payload.shearableBlockRegistryIds()) {
            if (id < 0) {
                throw new IllegalArgumentException("Negative block registry id: " + id);
            }
            writeVarInt(output, id);
        }
        writeIds(output, payload.blockProviderIds());
        writeIds(output, payload.entityProviderIds());
        return output.toByteArray();
    }

    public static ServerPing decode(byte[] payload) {
        Objects.requireNonNull(payload, "payload");
        Reader reader = new Reader(payload);
        String config = reader.readUtf();
        int blockCount = reader.readCount(MAX_BLOCKS, "shearable block");
        var blocks = new java.util.ArrayList<Integer>(blockCount);
        for (int i = 0; i < blockCount; i++) {
            int id = reader.readVarInt();
            if (id < 0) {
                throw new IllegalArgumentException("Negative block registry id at index " + i);
            }
            blocks.add(id);
        }
        List<String> blockProviders = reader.readIds("block provider");
        List<String> entityProviders = reader.readIds("entity provider");
        if (!reader.isExhausted()) {
            throw new IllegalArgumentException("Trailing bytes after Jade server_ping_v1 payload");
        }
        return new ServerPing(config, blocks, blockProviders, entityProviders);
    }

    private static void writeIds(ByteArrayOutputStream output, List<String> ids) {
        if (ids.size() > MAX_PROVIDERS) {
            throw new IllegalArgumentException("Too many provider ids: " + ids.size());
        }
        writeVarInt(output, ids.size());
        for (String id : ids) {
            if (id == null || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IllegalArgumentException("Invalid namespaced provider id: " + id);
            }
            writeUtf(output, id);
        }
    }

    private static void writeUtf(ByteArrayOutputStream output, String value) {
        byte[] bytes = Objects.requireNonNull(value, "string").getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_STRING_BYTES) {
            throw new IllegalArgumentException("UTF-8 string exceeds " + MAX_STRING_BYTES + " bytes");
        }
        writeVarInt(output, bytes.length);
        output.writeBytes(bytes);
    }

    private static void writeVarInt(ByteArrayOutputStream output, int value) {
        while ((value & 0xFFFFFF80) != 0) {
            output.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        output.write(value);
    }

    public record ServerPing(
            String serverConfig,
            List<Integer> shearableBlockRegistryIds,
            List<String> blockProviderIds,
            List<String> entityProviderIds) {
        public ServerPing {
            Objects.requireNonNull(serverConfig, "serverConfig");
            shearableBlockRegistryIds = List.copyOf(shearableBlockRegistryIds);
            blockProviderIds = List.copyOf(blockProviderIds);
            entityProviderIds = List.copyOf(entityProviderIds);
            if (shearableBlockRegistryIds.size() > MAX_BLOCKS) {
                throw new IllegalArgumentException("Too many shearable block ids");
            }
            if (blockProviderIds.size() > MAX_PROVIDERS || entityProviderIds.size() > MAX_PROVIDERS) {
                throw new IllegalArgumentException("Too many provider ids");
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

        private List<String> readIds(String label) {
            int count = readCount(MAX_PROVIDERS, label);
            var values = new java.util.ArrayList<String>(count);
            for (int i = 0; i < count; i++) {
                String id = readUtf();
                if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                    throw new IllegalArgumentException("Invalid " + label + " id at index " + i + ": " + id);
                }
                values.add(id);
            }
            return List.copyOf(values);
        }

        private String readUtf() {
            int length = readVarInt();
            if (length < 0 || length > MAX_STRING_BYTES || length > bytes.length - cursor) {
                throw new IllegalArgumentException("Invalid UTF-8 byte length: " + length);
            }
            try {
                String result = StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes, cursor, length)).toString();
                cursor += length;
                return result;
            } catch (CharacterCodingException e) {
                throw new IllegalArgumentException("Malformed UTF-8 string", e);
            }
        }

        private int readVarInt() {
            int result = 0;
            for (int position = 0; position < 35; position += 7) {
                if (cursor >= bytes.length) {
                    throw new IllegalArgumentException("Truncated VarInt");
                }
                int current = bytes[cursor++] & 0xFF;
                result |= (current & 0x7F) << position;
                if ((current & 0x80) == 0) {
                    return result;
                }
            }
            throw new IllegalArgumentException("VarInt exceeds five bytes");
        }

        private boolean isExhausted() {
            return cursor == bytes.length;
        }
    }
}
