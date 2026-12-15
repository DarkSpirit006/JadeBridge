package com.darkspirit69.jadebridge.protocol;

import com.darkspirit69.jadebridge.ResourceId;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Body of {@code jade:server_handshake}. Field order is fixed by the Jade record
 * {@code ServerHandshakePacket(config, shearableBlocks, blockProviderIds, entityProviderIds)}:
 * a config map, the raw registry ids of shearable blocks, then the two provider id lists.
 * Neutral UIDs use their validated namespaced UTF-8 form, identical to Identifier.STREAM_CODEC.
 */
public final class ServerHandshake {

    public static byte[] encode(
            Map<ResourceId, Object> serverConfig,
            List<Integer> shearableBlockIds,
            List<ResourceId> blockProviderIds,
            List<ResourceId> entityProviderIds) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            encode(buf, serverConfig, shearableBlockIds, blockProviderIds, entityProviderIds);
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return bytes;
        } finally {
            buf.release();
        }
    }

    public static void encode(
            FriendlyByteBuf buf,
            Map<ResourceId, Object> serverConfig,
            List<Integer> shearableBlockIds,
            List<ResourceId> blockProviderIds,
            List<ResourceId> entityProviderIds) {
        buf.writeVarInt(serverConfig.size());
        for (Map.Entry<ResourceId, Object> entry : serverConfig.entrySet()) {
            buf.writeUtf(entry.getKey().toString());
            PrimitiveValue.STREAM_CODEC.encode(buf, entry.getValue());
        }
        buf.writeVarInt(shearableBlockIds.size());
        for (int blockId : shearableBlockIds) {
            buf.writeVarInt(blockId);
        }
        encodeIdList(buf, blockProviderIds);
        encodeIdList(buf, entityProviderIds);
    }

    private static void encodeIdList(FriendlyByteBuf buf, List<ResourceId> ids) {
        buf.writeVarInt(ids.size());
        for (ResourceId id : ids) {
            buf.writeUtf(id.toString());
        }
    }

    private ServerHandshake() {
    }
}
