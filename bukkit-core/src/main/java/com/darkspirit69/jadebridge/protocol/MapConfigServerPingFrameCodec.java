package com.darkspirit69.jadebridge.protocol;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * JDK framing for Jade 16.0.4 {@code jade:server_ping_v1}, pinned to
 * {@code 80a21e4a27b13706779d602c45f559ba6bd12861} {@code ServerPingPacket.java:23-39}.
 * Its four fields have the same binary envelope as modern server handshake, on a different channel.
 * Numeric encoder limits are identical to {@link ServerHandshakeFrameCodec}.
 */
public final class MapConfigServerPingFrameCodec {
    private MapConfigServerPingFrameCodec() {
    }

    public static byte[] encode(ServerPing packet) {
        Objects.requireNonNull(packet, "packet");
        return ServerHandshakeFrameCodec.encode(new ServerHandshakeFrameCodec.ServerHandshake(
                packet.serverConfig(), packet.shearableBlockRegistryIds(),
                packet.blockProviderIds(), packet.entityProviderIds()));
    }

    public static ServerPing decode(byte[] bytes) {
        var frame = ServerHandshakeFrameCodec.decode(bytes);
        return new ServerPing(frame.serverConfig(), frame.shearableBlockRegistryIds(),
                frame.blockProviderIds(), frame.entityProviderIds());
    }

    public record ServerPing(
            Map<ResourceId, Object> serverConfig,
            List<Integer> shearableBlockRegistryIds,
            List<ResourceId> blockProviderIds,
            List<ResourceId> entityProviderIds) {
        public ServerPing {
            var checked = new ServerHandshakeFrameCodec.ServerHandshake(
                    serverConfig, shearableBlockRegistryIds, blockProviderIds, entityProviderIds);
            serverConfig = checked.serverConfig();
            shearableBlockRegistryIds = checked.shearableBlockRegistryIds();
            blockProviderIds = checked.blockProviderIds();
            entityProviderIds = checked.entityProviderIds();
        }
    }
}
