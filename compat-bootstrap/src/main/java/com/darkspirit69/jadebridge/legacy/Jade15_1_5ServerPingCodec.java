package com.darkspirit69.jadebridge.legacy;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * JDK-only Jade 15.1.5 {@code jade:server_ping_v1} codec, pinned to
 * Snownee/Jade {@code ea835b1e6c43a041966af897d98ae202a39eee42}.
 * Unlike later 15.x pings, this wire shape contains only config JSON and shearable block ids.
 */
public final class Jade15_1_5ServerPingCodec {
    public static final int MAX_PACKET_BYTES = 32 * 1024;
    public static final int MAX_CONFIG_BYTES = 16 * 1024;
    public static final int MAX_BLOCKS = 4_096;

    private Jade15_1_5ServerPingCodec() {
    }

    public static byte[] encode(ServerPing ping) {
        Objects.requireNonNull(ping, "ping");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeUtf(out, ping.serverConfigJson());
        writeVarInt(out, ping.shearableBlockRegistryIds().size());
        for (int id : ping.shearableBlockRegistryIds()) {
            if (id < 0) throw new IllegalArgumentException("Negative block registry id: " + id);
            writeVarInt(out, id);
        }
        if (out.size() > MAX_PACKET_BYTES) throw new IllegalArgumentException("Oversized Jade 15.1.5 ping");
        return out.toByteArray();
    }

    public static ServerPing decode(byte[] bytes) {
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.length > MAX_PACKET_BYTES) throw new IllegalArgumentException("Oversized Jade 15.1.5 ping");
        Reader in = new Reader(bytes);
        String config = in.readUtf(MAX_CONFIG_BYTES);
        int count = in.readVarInt();
        if (count < 0 || count > MAX_BLOCKS) throw new IllegalArgumentException("Invalid shearable-block count: " + count);
        List<Integer> blocks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int id = in.readVarInt();
            if (id < 0) throw new IllegalArgumentException("Negative block registry id at index " + i);
            blocks.add(id);
        }
        if (!in.exhausted()) throw new IllegalArgumentException("Trailing bytes in Jade 15.1.5 ping");
        return new ServerPing(config, blocks);
    }

    private static void writeUtf(ByteArrayOutputStream out, String value) {
        byte[] bytes = Objects.requireNonNull(value, "serverConfigJson").getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_CONFIG_BYTES) throw new IllegalArgumentException("Oversized Jade config JSON");
        writeVarInt(out, bytes.length);
        out.writeBytes(bytes);
    }

    private static void writeVarInt(ByteArrayOutputStream out, int value) {
        while ((value & ~0x7f) != 0) {
            out.write((value & 0x7f) | 0x80);
            value >>>= 7;
        }
        out.write(value);
    }

    public record ServerPing(String serverConfigJson, List<Integer> shearableBlockRegistryIds) {
        public ServerPing {
            Objects.requireNonNull(serverConfigJson, "serverConfigJson");
            shearableBlockRegistryIds = List.copyOf(shearableBlockRegistryIds);
            if (shearableBlockRegistryIds.size() > MAX_BLOCKS) {
                throw new IllegalArgumentException("Too many shearable block ids");
            }
        }
    }

    private static final class Reader {
        private final byte[] bytes;
        private int cursor;
        private Reader(byte[] bytes) { this.bytes = bytes; }

        private String readUtf(int maximum) {
            int length = readVarInt();
            if (length < 0 || length > maximum || length > bytes.length - cursor) {
                throw new IllegalArgumentException("Invalid Jade config string length: " + length);
            }
            try {
                String value = StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes, cursor, length)).toString();
                cursor += length;
                return value;
            } catch (CharacterCodingException e) {
                throw new IllegalArgumentException("Malformed UTF-8 in Jade config", e);
            }
        }

        private int readVarInt() {
            int result = 0;
            for (int shift = 0; shift < 35; shift += 7) {
                if (cursor >= bytes.length) throw new IllegalArgumentException("Truncated Jade VarInt");
                int b = bytes[cursor++] & 0xff;
                result |= (b & 0x7f) << shift;
                if ((b & 0x80) == 0) return result;
            }
            throw new IllegalArgumentException("Jade VarInt exceeds five bytes");
        }

        private boolean exhausted() { return cursor == bytes.length; }
    }
}
