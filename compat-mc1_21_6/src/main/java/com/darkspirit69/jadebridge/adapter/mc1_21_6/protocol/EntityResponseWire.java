package com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Shared Jade ReceiveDataPacket validation and CompoundTag encode body for the
 * entity-response codecs. The 1.21.6 and 1.21.8 implementations encode
 * byte-identically here; each era supplies its own effects stream codec.
 */
public final class EntityResponseWire {
    private static final String MOB_GROWTH_PROVIDER_ID = "minecraft:mob_growth";
    private static final String STATUS_EFFECTS_PROVIDER_ID = "minecraft:potion_effects";
    private static final int MAX_EFFECTS = 256;

    private EntityResponseWire() {
    }

    public static <E> byte[] encode(RegistryAccess registryAccess, int entityId, Integer mobGrowthTicks,
                                    List<E> visibleEffects, StreamCodec<RegistryFriendlyByteBuf, List<E>> effectsCodec) {
        if (entityId < 0) {
            throw new IllegalArgumentException("Negative server entity id: " + entityId);
        }
        if (mobGrowthTicks != null && mobGrowthTicks <= 0) {
            throw new IllegalArgumentException("Mob-growth ticks must be positive when present");
        }
        if (visibleEffects == null || visibleEffects.size() > MAX_EFFECTS) {
            throw new IllegalArgumentException("Invalid visible effect count");
        }

        CompoundTag data = new CompoundTag();
        data.putInt("EntityId", entityId);
        if (mobGrowthTicks != null) {
            RegistryFriendlyByteBuf providerData = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryAccess);
            try {
                // MobGrowthProvider uses VAR_INT and StreamServerDataProvider stores it as a byte-array tag.
                ByteBufCodecs.VAR_INT.encode(providerData, mobGrowthTicks);
                byte[] encoded = new byte[providerData.readableBytes()];
                providerData.readBytes(encoded);
                data.put(MOB_GROWTH_PROVIDER_ID, new ByteArrayTag(encoded));
            } finally {
                providerData.release();
            }
        }
        if (!visibleEffects.isEmpty()) {
            RegistryFriendlyByteBuf providerData = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryAccess);
            try {
                // Jade 19.0.1 StatusEffectsProvider writes List<MobEffectInstance> with this codec.
                effectsCodec.encode(providerData, List.copyOf(visibleEffects));
                byte[] encoded = new byte[providerData.readableBytes()];
                providerData.readBytes(encoded);
                data.put(STATUS_EFFECTS_PROVIDER_ID, new ByteArrayTag(encoded));
            } finally {
                providerData.release();
            }
        }

        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryAccess);
        try {
            ByteBufCodecs.COMPOUND_TAG.encode(output, data);
            byte[] bytes = new byte[output.readableBytes()];
            output.readBytes(bytes);
            return bytes;
        } finally {
            output.release();
        }
    }
}
