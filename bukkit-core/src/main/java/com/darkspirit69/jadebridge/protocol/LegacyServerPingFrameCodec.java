package com.darkspirit69.jadebridge.protocol;

import com.darkspirit69.jadebridge.ResourceId;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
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
        writeBlockIds(output, packet.shearableBlockRegistryIds());
        if (layout.providerLists) {
            writeIds(output, packet.blockProviderIds());
            writeIds(output, packet.entityProviderIds());
        }
        return WirePrimitives.finish(output, "Jade server_ping_v1");
    }

    public static ServerPing decode(Layout layout, byte[] bytes) {
        Objects.requireNonNull(layout, "layout");
        WirePrimitives.Reader input = new WirePrimitives.Reader(bytes, "Jade server_ping_v1");
        String config = input.readUtf();
        List<Integer> blocks = readBlockIds(input);
        List<ResourceId> blockProviders = layout.providerLists ? readIds(input, "block provider") : List.of();
        List<ResourceId> entityProviders = layout.providerLists ? readIds(input, "entity provider") : List.of();
        input.requireExhausted("Jade server_ping_v1");
        return new ServerPing(config, blocks, blockProviders, entityProviders);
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
