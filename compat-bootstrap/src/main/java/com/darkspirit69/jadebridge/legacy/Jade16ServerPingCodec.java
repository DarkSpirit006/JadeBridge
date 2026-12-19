package com.darkspirit69.jadebridge.legacy;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Java-only Jade 16.0.4 {@code server_ping_v1} codec (Minecraft 1.21.3), pinned to
 * Snownee/Jade commit 80a21e4a27b13706779d602c45f559ba6bd12861.
 * Wire primitives and the bounded reader live in {@link LegacyPingWire}.
 */
public final class Jade16ServerPingCodec {
    public static final int MAX_STRING_BYTES = 32_767;
    public static final int MAX_BLOCKS = 4_096;
    public static final int MAX_PROVIDERS = 256;
    public static final int MAX_CONFIG_ENTRIES = 256;
    public static final int MAX_PACKET_BYTES = 32 * 1024;

    private Jade16ServerPingCodec() {
    }

    public static byte[] encode(ServerPing packet) {
        Objects.requireNonNull(packet, "packet");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        LegacyPingWire.writeVarInt(output, packet.serverConfig().size());
        packet.serverConfig().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    LegacyPingWire.writeIdentifier(output, entry.getKey());
                    LegacyPingWire.writePrimitive(output, entry.getValue());
                });
        LegacyPingWire.writeVarInt(output, packet.shearableBlockRegistryIds().size());
        for (int id : packet.shearableBlockRegistryIds()) {
            if (id < 0) {
                throw new IllegalArgumentException("Negative block registry id: " + id);
            }
            LegacyPingWire.writeVarInt(output, id);
        }
        LegacyPingWire.writeIdentifiers(output, packet.blockProviderIds());
        LegacyPingWire.writeIdentifiers(output, packet.entityProviderIds());
        if (output.size() > MAX_PACKET_BYTES) {
            throw new IllegalArgumentException("Oversized Jade 16 server ping: " + output.size());
        }
        return output.toByteArray();
    }

    public static ServerPing decode(byte[] bytes) {
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.length > MAX_PACKET_BYTES) {
            throw new IllegalArgumentException("Oversized Jade 16 server ping");
        }
        LegacyPingWire.DecodedPacket packet = LegacyPingWire.readPacket(bytes, "ping");
        return new ServerPing(packet.config(), packet.blocks(), packet.blockProviders(), packet.entityProviders());
    }

    public record ServerPing(
            Map<String, Object> serverConfig,
            List<Integer> shearableBlockRegistryIds,
            List<String> blockProviderIds,
            List<String> entityProviderIds) {
        public ServerPing {
            serverConfig = Map.copyOf(serverConfig);
            shearableBlockRegistryIds = List.copyOf(shearableBlockRegistryIds);
            blockProviderIds = List.copyOf(blockProviderIds);
            entityProviderIds = List.copyOf(entityProviderIds);
            if (serverConfig.size() > MAX_CONFIG_ENTRIES || shearableBlockRegistryIds.size() > MAX_BLOCKS
                    || blockProviderIds.size() > MAX_PROVIDERS || entityProviderIds.size() > MAX_PROVIDERS) {
                throw new IllegalArgumentException("Jade 16 server ping exceeds a collection bound");
            }
        }
    }
}
