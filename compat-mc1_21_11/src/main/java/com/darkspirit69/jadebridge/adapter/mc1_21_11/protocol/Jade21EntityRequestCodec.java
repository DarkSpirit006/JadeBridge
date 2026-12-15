package com.darkspirit69.jadebridge.adapter.mc1_21_11.protocol;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import org.joml.Vector3fc;

/** Decoder for Jade 21.1.6 EntityAccessorImpl.SyncData and RequestEntityPacket.CODEC at commit 31563859c116507babfe2824fe34979a597cab5b. */
public final class Jade21EntityRequestCodec {
    public static final int MOB_GROWTH_PROVIDER_INDEX = 0;
    public static final int STATUS_EFFECTS_PROVIDER_INDEX = 1;
    public static final int MAX_PROVIDERS = 256;
    public static final int MAX_PACKET_BYTES = 32 * 1024;

    private Jade21EntityRequestCodec() {
    }

    public static Request decode(byte[] bytes, RegistryAccess registryAccess) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_PACKET_BYTES) {
            throw new IllegalArgumentException("Invalid Jade request_entity payload length");
        }
        RegistryFriendlyByteBuf input = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), registryAccess);
        try {
            // Pinned upstream order: showDetails BOOL, entity id VAR_INT, partIndex VAR_INT,
            // hitVec VECTOR3F, syncData COMPOUND_TAG; RequestEntityPacket appends provider-index list.
            boolean showDetails = ByteBufCodecs.BOOL.decode(input);
            int entityId = ByteBufCodecs.VAR_INT.decode(input);
            int partIndex = ByteBufCodecs.VAR_INT.decode(input);
            Vector3fc hitVector = ByteBufCodecs.VECTOR3F.decode(input);
            CompoundTag syncData = ByteBufCodecs.COMPOUND_TAG.decode(input);
            if (entityId < 0) {
                throw new IllegalArgumentException("Negative Jade entity id: " + entityId);
            }
            // The adapter deliberately supports ordinary entities only. Ender-dragon part
            // requests are rejected until their parent/part mapping has its own tests.
            if (partIndex != -1) {
                throw new IllegalArgumentException("Unsupported Jade entity part index: " + partIndex);
            }
            if (!Float.isFinite(hitVector.x()) || !Float.isFinite(hitVector.y()) || !Float.isFinite(hitVector.z())) {
                throw new IllegalArgumentException("Non-finite Jade entity hit vector");
            }
            int count = input.readVarInt();
            if (count < 0 || count > MAX_PROVIDERS) {
                throw new IllegalArgumentException("Invalid Jade entity provider count: " + count);
            }
            List<Integer> providerIndices = new ArrayList<>(count);
            for (int index = 0; index < count; index++) {
                int providerIndex = input.readVarInt();
                if (providerIndex != MOB_GROWTH_PROVIDER_INDEX
                        && providerIndex != STATUS_EFFECTS_PROVIDER_INDEX) {
                    throw new IllegalArgumentException("Unknown Jade entity provider index: " + providerIndex);
                }
                if (providerIndices.contains(providerIndex)) {
                    throw new IllegalArgumentException("Duplicate Jade entity provider index: " + providerIndex);
                }
                providerIndices.add(providerIndex);
            }
            if (input.isReadable()) {
                throw new IllegalArgumentException("Trailing bytes in Jade request_entity payload");
            }
            return new Request(showDetails, entityId, partIndex, hitVector, syncData,
                    List.copyOf(providerIndices));
        } catch (RuntimeException e) {
            if (e instanceof IllegalArgumentException illegal) {
                throw illegal;
            }
            throw new IllegalArgumentException("Malformed or truncated Jade request_entity payload", e);
        } finally {
            input.release();
        }
    }

    public record Request(
            boolean showDetails,
            int entityId,
            int partIndex,
            Vector3fc hitVector,
            CompoundTag syncData,
            List<Integer> providerIndices) {
    }
}
