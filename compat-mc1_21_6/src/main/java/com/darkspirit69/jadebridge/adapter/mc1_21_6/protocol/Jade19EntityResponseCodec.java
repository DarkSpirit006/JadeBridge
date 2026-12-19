package com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol;

import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.effect.MobEffectInstance;

/** Encodes Jade 19.0.1 ReceiveDataPacket data for the implemented entity providers. */
public class Jade19EntityResponseCodec {
    public static final String MOB_GROWTH_PROVIDER_ID = "minecraft:mob_growth";
    public static final String STATUS_EFFECTS_PROVIDER_ID = "minecraft:potion_effects";
    public static final int MAX_EFFECTS = 256;
    private static final StreamCodec<RegistryFriendlyByteBuf, List<MobEffectInstance>> EFFECTS_CODEC =
            ByteBufCodecs.<RegistryFriendlyByteBuf, MobEffectInstance>list().apply(MobEffectInstance.STREAM_CODEC);

    protected Jade19EntityResponseCodec() {
    }

    /**
     * @param mobGrowthTicks remaining baby-growth ticks, or {@code null} when absent
     */
    public static byte[] encode(RegistryAccess registryAccess, int entityId, Integer mobGrowthTicks) {
        return encode(registryAccess, entityId, mobGrowthTicks, List.of());
    }

    /** Encodes the raw stream-provider bytes used by Jade 19.0.1. */
    public static byte[] encode(RegistryAccess registryAccess, int entityId, Integer mobGrowthTicks,
                                List<MobEffectInstance> visibleEffects) {
        return EntityResponseWire.encode(registryAccess, entityId, mobGrowthTicks, visibleEffects,
                EFFECTS_CODEC);
    }
}
