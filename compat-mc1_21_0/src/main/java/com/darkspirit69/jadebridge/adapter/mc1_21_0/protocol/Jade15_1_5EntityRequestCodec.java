package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import org.joml.Vector3f;

/** Jade 15.1.5 EntityAccessorImpl.SyncData plus RequestEntityPacket (no provider-index suffix). */
public final class Jade15_1_5EntityRequestCodec {
    private Jade15_1_5EntityRequestCodec() { }

    public static Request decode(byte[] bytes, RegistryAccess registries) {
        if (bytes == null || bytes.length == 0 || bytes.length > 32 * 1024) {
            throw new IllegalArgumentException("Invalid Jade request_entity length");
        }
        RegistryFriendlyByteBuf in = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), registries);
        try {
            boolean details = ByteBufCodecs.BOOL.decode(in);
            int entityId = ByteBufCodecs.VAR_INT.decode(in);
            int partIndex = ByteBufCodecs.VAR_INT.decode(in);
            Vector3f hit = ByteBufCodecs.VECTOR3F.decode(in);
            if (entityId < 0) throw new IllegalArgumentException("Negative entity id");
            if (partIndex < -1) throw new IllegalArgumentException("Invalid entity part index");
            if (!Float.isFinite(hit.x) || !Float.isFinite(hit.y) || !Float.isFinite(hit.z)) {
                throw new IllegalArgumentException("Non-finite hit vector");
            }
            if (in.isReadable()) throw new IllegalArgumentException("Trailing request_entity bytes");
            return new Request(details, entityId, partIndex, hit);
        } catch (RuntimeException e) {
            if (e instanceof IllegalArgumentException illegal) throw illegal;
            throw new IllegalArgumentException("Truncated or malformed Jade request_entity", e);
        } finally {
            in.release();
        }
    }

    public record Request(boolean showDetails, int entityId, int partIndex, Vector3f hit) { }
}
