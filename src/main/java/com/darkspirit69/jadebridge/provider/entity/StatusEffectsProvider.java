package com.darkspirit69.jadebridge.provider.entity;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.provider.EntityContext;
import com.darkspirit69.jadebridge.provider.EntityDataProvider;
import com.darkspirit69.jadebridge.effect.EffectClock;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.NonNull;

/**
 * {@code minecraft:potion_effects} — the visible active effects, each with the wall
 * clock times Jade's client needs for its fade-in animation. The times come from
 * the instance-scoped {@link EffectClock}, fed by Bukkit's EntityPotionEffectEvent
 * instead of Jade's MobEffectInstance mixin.
 */
public final class StatusEffectsProvider implements EntityDataProvider {

    public static final StatusEffectsProvider INSTANCE = new StatusEffectsProvider();
    public static final ResourceId ID = ResourceId.withDefaultNamespace("potion_effects");

    private record Effect(MobEffectInstance effect, long updateTime, long addTime) {
        static final StreamCodec<RegistryFriendlyByteBuf, Effect> CODEC = StreamCodec.composite(
                MobEffectInstance.STREAM_CODEC,
                (@NonNull Effect effect) -> effect.effect(),
                ByteBufCodecs.LONG,
                (@NonNull Effect effect) -> effect.updateTime(),
                ByteBufCodecs.LONG,
                (@NonNull Effect effect) -> effect.addTime(),
                (MobEffectInstance effect, @NonNull Long updateTime, @NonNull Long addTime) ->
                        new Effect(effect, updateTime, addTime));
    }

    private static final StreamCodec<RegistryFriendlyByteBuf, List<Effect>> CODEC =
            ByteBufCodecs.<RegistryFriendlyByteBuf, Effect>list().apply(Effect.CODEC);

    private StatusEffectsProvider() {
    }

    @Override
    public ResourceId id() {
        return ID;
    }

    @Override
    public void appendServerData(EntityContext context) {
        if (!(context.entity() instanceof LivingEntity living)) {
            return;
        }
        List<Effect> effects = living.getActiveEffects().stream()
                .filter((@NonNull MobEffectInstance effect) -> effect.isVisible())
                .map(instance -> toEffect(context.runtime().effectClock(), living, instance))
                .toList();
        if (effects.isEmpty()) {
            return;
        }
        context.put(ID, CODEC, effects);
    }

    private static Effect toEffect(EffectClock clock, LivingEntity entity, MobEffectInstance instance) {
        Holder<MobEffect> holder = instance.getEffect();
        ResourceId effectId = ResourceId.parse(BuiltInRegistries.MOB_EFFECT.getKey(holder.value()).toString());
        long addTime = clock.addTime(entity.getUUID(), effectId);
        long updateTime = clock.updateTime(entity.getUUID(), effectId);
        return new Effect(instance, updateTime, addTime);
    }
}
