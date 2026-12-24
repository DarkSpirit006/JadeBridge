package com.darkspirit69.jadebridge.adapter.mc1_21_8.protocol;

import com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol.EntityResponseWire;
import java.util.List;
import net.minecraft.core.RegistryAccess;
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
        return EntityResponseWire.encode(registryAccess, entityId, mobGrowthTicks, visibleEffects,
                EFFECTS_CODEC);
    }

    public record Effect(MobEffectInstance effect, long updateTime, long addTime) {
        public Effect {
            if (effect == null || updateTime < 0 || addTime < 0) {
                throw new IllegalArgumentException("Invalid Jade 19.x effect value");
            }
        }
    }
}
