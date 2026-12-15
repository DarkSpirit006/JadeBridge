package com.darkspirit69.jadebridge.protocol;

import com.darkspirit69.jadebridge.ResourceId;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * JDK server-handshake envelope shared by Jade 17 through 21:
 * fabric-17.2.2 {@code 06be534bd9cb9a28d308f8c9b9baf5db7b70d120}
 * {@code ServerHandshakePacket.java:26-41} and fabric-21.1.6
 * {@code b068e32393fd8239cc0cbb28def5454033dc7360} {@code ServerHandshakePacket.java:24-39}.
 * Primitive decoding follows {@code JadeCodecs.java:82-100} in 21.1.6.
 *
 * <p>Encoding is intentionally limited to the independently golden-pinned primitive
 * subset (boolean, compact ints 0..107, string, enum name). Jade 17.2.2
 * {@code JadeCodecs.java:106-134} and 21.1.6 {@code JadeCodecs.java:102-130} omit
 * omit tag 2 for non-compact ints and continue within the Number branch after
 * writing a float; those numeric encoder branches are deferred rather than copied.
 */
public final class ServerHandshakeFrameCodec {
    private ServerHandshakeFrameCodec() {
    }

    public static byte[] encode(ServerHandshake packet) {
        Objects.requireNonNull(packet, "packet");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        WirePrimitives.writeVarInt(output, packet.serverConfig().size());
        for (Map.Entry<ResourceId, Object> entry : packet.serverConfig().entrySet()) {
            WirePrimitives.writeUtf(output, entry.getKey().toString());
            writeGoldenPrimitive(output, entry.getValue());
        }
        writeBlockIds(output, packet.shearableBlockRegistryIds());
        writeIds(output, packet.blockProviderIds());
        writeIds(output, packet.entityProviderIds());
        return WirePrimitives.finish(output, "Jade server_handshake");
    }

    public static ServerHandshake decode(byte[] bytes) {
        WirePrimitives.Reader input = new WirePrimitives.Reader(bytes, "Jade server_handshake");
        int configCount = input.readCount(WirePrimitives.MAX_CONFIG_ENTRIES, "config entry");
        Map<ResourceId, Object> config = new LinkedHashMap<>(Math.min(configCount, 16));
        for (int i = 0; i < configCount; i++) {
            ResourceId key = ResourceId.parse(input.readUtf());
            Object value = readPrimitive(input);
            if (config.putIfAbsent(key, value) != null) {
                throw new IllegalArgumentException("Duplicate Jade config key: " + key);
            }
        }
        List<Integer> blocks = readBlockIds(input);
        List<ResourceId> blockProviders = readIds(input, "block provider");
        List<ResourceId> entityProviders = readIds(input, "entity provider");
        input.requireExhausted("Jade server_handshake");
        return new ServerHandshake(config, blocks, blockProviders, entityProviders);
    }

    private static void writeGoldenPrimitive(ByteArrayOutputStream output, Object value) {
        Objects.requireNonNull(value, "config value");
        if (value instanceof Boolean bool) {
            output.write(bool ? 1 : 0);
        } else if (value instanceof Number number) {
            float asFloat = number.floatValue();
            int asInt = number.intValue();
            if (!Float.isFinite(asFloat) || asFloat != asInt || number.doubleValue() != asInt
                    || asInt < 0 || asInt > Byte.MAX_VALUE - 20) {
                throw new IllegalArgumentException(
                        "Non-compact Jade numeric config encoding is deferred pending upstream qualification");
            }
            output.write(asInt + 20);
        } else if (value instanceof String text) {
            output.write(4);
            WirePrimitives.writeUtf(output, text);
        } else if (value instanceof Enum<?> enumValue) {
            output.write(4);
            WirePrimitives.writeUtf(output, enumValue.name());
        } else {
            throw new IllegalArgumentException("Unsupported Jade config primitive: " + value.getClass().getName());
        }
    }

    private static Object readPrimitive(WirePrimitives.Reader input) {
        byte tag = input.readByte();
        if (tag == 0) {
            return Boolean.FALSE;
        } else if (tag == 1) {
            return Boolean.TRUE;
        } else if (tag == 2) {
            return input.readVarInt();
        } else if (tag == 3) {
            return input.readFloat();
        } else if (tag == 4) {
            return input.readUtf();
        } else if (tag > 20) {
            return (int) tag - 20;
        }
        throw new IllegalArgumentException("Unknown Jade primitive type: " + tag);
    }

    private static void writeBlockIds(ByteArrayOutputStream output, List<Integer> ids) {
        if (ids.size() > WirePrimitives.MAX_BLOCKS) {
            throw new IllegalArgumentException("Too many shearable block IDs");
        }
        WirePrimitives.writeVarInt(output, ids.size());
        for (int id : ids) {
            if (id < 0) {
                throw new IllegalArgumentException("Negative block registry ID: " + id);
            }
            WirePrimitives.writeVarInt(output, id);
        }
    }

    private static List<Integer> readBlockIds(WirePrimitives.Reader input) {
        int count = input.readCount(WirePrimitives.MAX_BLOCKS, "shearable block");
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

    private static void writeIds(ByteArrayOutputStream output, List<ResourceId> ids) {
        if (ids.size() > WirePrimitives.MAX_PROVIDERS) {
            throw new IllegalArgumentException("Too many provider IDs");
        }
        WirePrimitives.writeVarInt(output, ids.size());
        for (ResourceId id : ids) {
            WirePrimitives.writeUtf(output, id.toString());
        }
    }

    private static List<ResourceId> readIds(WirePrimitives.Reader input, String label) {
        int count = input.readCount(WirePrimitives.MAX_PROVIDERS, label);
        List<ResourceId> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(ResourceId.parse(input.readUtf()));
        }
        return List.copyOf(ids);
    }

    public record ServerHandshake(
            Map<ResourceId, Object> serverConfig,
            List<Integer> shearableBlockRegistryIds,
            List<ResourceId> blockProviderIds,
            List<ResourceId> entityProviderIds) {
        public ServerHandshake {
            Objects.requireNonNull(serverConfig, "serverConfig");
            if (serverConfig.size() > WirePrimitives.MAX_CONFIG_ENTRIES) {
                throw new IllegalArgumentException("Too many Jade config entries");
            }
            Map<ResourceId, Object> ordered = new LinkedHashMap<>();
            serverConfig.forEach((key, value) -> ordered.put(
                    Objects.requireNonNull(key, "config key"), Objects.requireNonNull(value, "config value")));
            serverConfig = Collections.unmodifiableMap(ordered);
            shearableBlockRegistryIds = List.copyOf(shearableBlockRegistryIds);
            blockProviderIds = List.copyOf(blockProviderIds);
            entityProviderIds = List.copyOf(entityProviderIds);
        }
    }
}
