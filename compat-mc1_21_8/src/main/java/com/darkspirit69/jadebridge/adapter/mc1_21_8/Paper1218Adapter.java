package com.darkspirit69.jadebridge.adapter.mc1_21_8;

import com.darkspirit69.jadebridge.adapter.mc1_21_6.Paper1216Adapter;
import com.darkspirit69.jadebridge.adapter.mc1_21_8.protocol.Jade19EntityRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_8.protocol.Jade19EntityResponseCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_8.protocol.LegacyEntityProviderPolicy;
import com.darkspirit69.jadebridge.legacy.JadeEffectTimeTracker;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.frog.Tadpole;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;

/**
 * Paper 1.21.8 adapter for Jade 19.3.2 legacy server_handshake and request channels.
 * Shares the 1.21.6 adapter body; keeps the 1.21.8 identity, the 1.21.8-era effect-time
 * entity response, and the event entry points.
 */
public class Paper1218Adapter extends Paper1216Adapter {

    private static final String ADAPTER_LABEL = "Paper 1.21.8 Jade 19.3.2";
    private static final String JADE_VERSION = "19.3.2";

    private final JadeEffectTimeTracker<String, MobEffectInstance> effectTimes = new JadeEffectTimeTracker<>();

    @Override
    protected String adapterLabel() {
        return ADAPTER_LABEL;
    }

    @Override
    protected String jadeVersionLabel() {
        return JADE_VERSION;
    }

    @Override
    public void disable() {
        effectTimes.clear();
        super.disable();
    }

    @Override
    public void onQuit(PlayerQuitEvent event) {
        effectTimes.clearEntity(event.getPlayer().getUniqueId());
        super.onQuit(event);
    }

    @Override
    protected void respondWithEntityData(ServerPlayer player, Entity target, EntityRequestView request) {
        Integer growthTicks = null;
        List<Jade19EntityResponseCodec.Effect> visibleEffects = List.of();
        if (request.providerIndices().contains(Jade19EntityRequestCodec.MOB_GROWTH_PROVIDER_INDEX)) {
            if (target instanceof AgeableMob ageable) {
                growthTicks = LegacyEntityProviderPolicy.mobGrowthTicksFromAge(ageable.getAge());
            } else if (target instanceof Tadpole tadpole) {
                growthTicks = LegacyEntityProviderPolicy.mobGrowthTicksFromTadpole(
                        LegacyEntityProviderPolicy.tadpoleTicksLeft(tadpole));
            }
        }
        if (request.providerIndices().contains(Jade19EntityRequestCodec.STATUS_EFFECTS_PROVIDER_INDEX)
                && target instanceof LivingEntity living) {
            long currentTimeMillis = System.currentTimeMillis();
            List<JadeEffectTimeTracker.Observation<String, MobEffectInstance>> observations =
                    living.getActiveEffects().stream()
                            .filter(MobEffectInstance::isVisible)
                            .map(effect -> new JadeEffectTimeTracker.Observation<>(
                                    BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value()).toString(),
                                    effect.getDuration(), effect.getAmplifier(), effect.isAmbient(), effect))
                            .toList();
            visibleEffects = effectTimes.update(target.getUUID(), observations, currentTimeMillis).stream()
                    .map(timed -> new Jade19EntityResponseCodec.Effect(
                            timed.value(), timed.updateTime(), timed.addTime()))
                    .toList();
        }
        byte[] response = Jade19EntityResponseCodec.encode(
                serverLevel(player).registryAccess(), target.getId(), growthTicks, visibleEffects);
        player.getBukkitEntity().sendPluginMessage(plugin, RECEIVE_DATA, response);
    }
    @EventHandler
    @Override
    public void onJoin(PlayerJoinEvent event) {
        super.onJoin(event);
    }
    @EventHandler
    @Override
    public void onChannelRegistered(PlayerRegisterChannelEvent event) {
        super.onChannelRegistered(event);
    }
    @EventHandler
    @Override
    public void onQuit(PlayerQuitEvent event) {
        super.onQuit(event);
    }
}
