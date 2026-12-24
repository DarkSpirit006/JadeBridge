package com.darkspirit69.jadebridge.protocol;

import com.darkspirit69.jadebridge.ResourceId;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Objects;

/**
 * Golden-pinned JDK framing for the two JSON-config Jade 15 server-ping layouts:
 * fabric-15.1.5 {@code 00349cf2782b4578b667f7024d65a79a662cec44}
 * {@code ServerPingPacket.java:20-28} and fabric-15.11.1
 * {@code 41cc9019eb10e0b6d692292fe46e31418ac87b81} {@code ServerPingPacket.java:23-38}.
 */
public final class LegacyServerPingFrameCodec {
    private LegacyServerPingFrameCodec() {
    }

    public enum Layout {
        JADE_15_1_5(false),
        JADE_15_11_1(true);

        private final boolean providerLists;

        Layout(boolean providerLists) {
            this.providerLists = providerLists;
        }
    }

    public static byte[] encode(Layout layout, ServerPing packet) {
        Objects.requireNonNull(layout, "layout");
        Objects.requireNonNull(packet, "packet");
        if (!layout.providerLists && (!packet.blockProviderIds().isEmpty() || !packet.entityProviderIds().isEmpty())) {
            throw new IllegalArgumentException("Jade 15.1.5 has no provider-list fields");
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        WirePrimitives.writeUtf(output, packet.serverConfigJson());
        WirePrimitives.writeBlockIds(output, packet.shearableBlockRegistryIds());
        if (layout.providerLists) {
            WirePrimitives.writeIds(output, packet.blockProviderIds());
            WirePrimitives.writeIds(output, packet.entityProviderIds());
        }
        return WirePrimitives.finish(output, "Jade server_ping_v1");
    }

    public static ServerPing decode(Layout layout, byte[] bytes) {
        Objects.requireNonNull(layout, "layout");
        WirePrimitives.Reader input = new WirePrimitives.Reader(bytes, "Jade server_ping_v1");
        String config = input.readUtf();
        List<Integer> blocks = WirePrimitives.readBlockIds(input);
        List<ResourceId> blockProviders = layout.providerLists ? WirePrimitives.readIds(input, "block provider") : List.of();
        List<ResourceId> entityProviders = layout.providerLists ? WirePrimitives.readIds(input, "entity provider") : List.of();
        input.requireExhausted("Jade server_ping_v1");
        return new ServerPing(config, blocks, blockProviders, entityProviders);
    }

    public record ServerPing(
            String serverConfigJson,
            List<Integer> shearableBlockRegistryIds,
            List<ResourceId> blockProviderIds,
            List<ResourceId> entityProviderIds) {
        public ServerPing {
            Objects.requireNonNull(serverConfigJson, "serverConfigJson");
            shearableBlockRegistryIds = List.copyOf(shearableBlockRegistryIds);
            blockProviderIds = List.copyOf(blockProviderIds);
            entityProviderIds = List.copyOf(entityProviderIds);
        }
    }
}
