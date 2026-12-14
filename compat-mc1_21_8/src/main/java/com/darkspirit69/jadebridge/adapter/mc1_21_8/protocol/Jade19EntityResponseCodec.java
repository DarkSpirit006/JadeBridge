package com.darkspirit69.jadebridge.adapter.mc1_21_8.protocol;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.effect.MobEffectInstance;

/** Encodes the Jade 19.3.2 ReceiveDataPacket contract for the implemented entity providers. */
public final class Jade19EntityResponseCodec {
    public static final String MOB_GROWTH_PROVIDER_ID = "minecraft:mob_growth";
    public static final String STATUS_EFFECTS_PROVIDER_ID = "minecraft:potion_effects";
    public static final int MAX_EFFECTS = 256;
    private static final StreamCodec<RegistryFriendlyByteBuf, Effect> EFFECT_CODEC = StreamCodec.composite(
            MobEffectInstance.STREAM_CODEC,
            Effect::effect,
            ByteBufCodecs.LONG,
            Effect::updateTime,
            ByteBufCodecs.LONG,
            Effect::addTime,
            Effect::new);
    static final StreamCodec<RegistryFriendlyByteBuf, List<Effect>> EFFECTS_CODEC =
            ByteBufCodecs.<RegistryFriendlyByteBuf, Effect>list().apply(EFFECT_CODEC);

    private Jade19EntityResponseCodec() {
    }

    /**
     * @param mobGrowthTicks remaining baby-growth ticks, or {@code null} when absent
     */
    public static byte[] encode(RegistryAccess registryAccess, int entityId, Integer mobGrowthTicks) {
        return encode(registryAccess, entityId, mobGrowthTicks, List.of());
    }

    /** Encodes each Jade 19.2+ effect as its instance followed by updateTime and addTime longs. */
    public static byte[] encode(RegistryAccess registryAccess, int entityId, Integer mobGrowthTicks,
                                List<Effect> visibleEffects) {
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
                EFFECTS_CODEC.encode(providerData, List.copyOf(visibleEffects));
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

    public record Effect(MobEffectInstance effect, long updateTime, long addTime) {
        public Effect {
            if (effect == null || updateTime < 0 || addTime < 0) {
                throw new IllegalArgumentException("Invalid Jade 19.x effect value");
            }
        }
    }
}
