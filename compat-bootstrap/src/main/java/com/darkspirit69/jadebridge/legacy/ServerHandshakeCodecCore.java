package com.darkspirit69.jadebridge.legacy;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Shared implementation behind the Jade 17-21 {@code server_handshake} codecs.
 * The per-Jade-era codec classes keep only their era identity and inherit this
 * byte-identical encode/decode skeleton. Wire primitives and the bounded reader
 * live in {@link LegacyPingWire}.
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
            throw new IllegalArgumentException("Oversized Jade 16 server handshake: " + output.size());
        }
        return output.toByteArray();
    }

    public static ServerHandshake decode(byte[] bytes) {
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.length > MAX_PACKET_BYTES) {
            throw new IllegalArgumentException("Oversized Jade 16 server handshake");
        }
        LegacyPingWire.DecodedPacket packet = LegacyPingWire.readPacket(bytes, "handshake");
        return new ServerHandshake(packet.config(), packet.blocks(), packet.blockProviders(), packet.entityProviders());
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
}
