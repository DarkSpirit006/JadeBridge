package com.darkspirit69.jadebridge.adapter.mc1_21_1;

import com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol.Jade15BlockRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol.Jade15BlockResponseCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol.Jade15EntityRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol.Jade15EntityResponseCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol.LegacyEntityProviderPolicy;
import com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol.LegacyRequestPolicy;
import com.darkspirit69.jadebridge.adapter.mc1_21_6.Paper1216PingAdapter;
import com.darkspirit69.jadebridge.legacy.Jade15ServerPingCodec;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Nameable;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.frog.Tadpole;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Experimental Paper 1.21.1 adapter, reflectively selectable for exact Paper 1.21.1 / Java 21+.
 * Loader/lifecycle smoke passed, but Jade client behavior remains unverified. Implements Jade
 * 15.11.1 server_ping_v1, jade:object_name block data, and public minecraft:mob_growth and
 * minecraft:potion_effects entity providers. Shares the ping lifecycle with the 1.21.3 adapter
 * and keeps the Jade 15 request quirks (provider permission gates, no chest name special-case).
 */
public final class Paper1211LegacyAdapter extends Paper1216PingAdapter {

    @Override
    protected String adapterLabel() {
        return "Paper 1.21.1 Jade 15.11.1";
    }

    @Override
    protected String jadeVersionLabel() {
        return "15.11.1";
    }

    @Override
    protected void logEnable(JavaPlugin plugin) {
        plugin.getLogger().warning(
                "Experimental Paper 1.21.1/Jade 15.11.1 adapter active; runtime compatibility is not yet verified.");
    }

    @Override
    protected void logDisable(JavaPlugin active) {
        active.getLogger().info("Paper 1.21.1 legacy adapter stopped.");
    }

    @Override
    protected byte[] encodeServerPing() {
        return Jade15ServerPingCodec.encode(new Jade15ServerPingCodec.ServerPing(
                "", List.of(), List.of(Jade15BlockResponseCodec.OBJECT_NAME_PROVIDER_ID),
                List.of(Jade15EntityResponseCodec.MOB_GROWTH_PROVIDER_ID,
                        Jade15EntityResponseCodec.STATUS_EFFECTS_PROVIDER_ID)));
    }

    @Override
    protected void handleBlockRequest(Player player, byte[] bytes) {
        UUID playerId = player.getUniqueId();
        boolean receiveReady = player.getListeningPluginChannels().contains(RECEIVE_DATA);
        if (plugin == null || !requestPolicy.admit(
                playerId, bytes.length, handshakes.isHandshaken(playerId), receiveReady, System.currentTimeMillis())) {
            return;
        }

        ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
        try {
            Jade15BlockRequestCodec.Request decoded = Jade15BlockRequestCodec.decode(
                    bytes, serverLevel(serverPlayer).registryAccess());
            respondWithBlockData(serverPlayer,
                    new BlockRequestView(decoded.hit(), decoded.providerIndices()));
        } catch (Exception e) {
            plugin.getLogger().log(Level.FINE, "Rejected malformed Jade 1.21.1 block request from "
                    + player.getName(), e);
        }
    }

    @Override
    protected void handleEntityRequest(Player player, byte[] bytes) {
        UUID playerId = player.getUniqueId();
        boolean receiveReady = player.getListeningPluginChannels().contains(RECEIVE_DATA);
        if (plugin == null || !requestPolicy.admitEntity(
                playerId, bytes.length, handshakes.isHandshaken(playerId), receiveReady, System.currentTimeMillis())) {
            return;
        }

        try {
            ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
            Jade15EntityRequestCodec.Request request = Jade15EntityRequestCodec.decode(
                    bytes, serverLevel(serverPlayer).registryAccess());
            for (int providerIndex : request.providerIndices()) {
                LegacyEntityProviderPolicy.Provider provider = LegacyEntityProviderPolicy.byWireIndex(providerIndex)
                        .orElseThrow(() -> new IllegalArgumentException("Unknown entity provider index: " + providerIndex));
                if (!provider.isAllowed(player::hasPermission)) {
                    return;
                }
            }
            Entity target = serverLevel(serverPlayer).getEntity(request.entityId());
            if (target == null) {
                return;
            }
            boolean targetable = target != serverPlayer && canBeTarget(target, serverPlayer);
            boolean loaded = serverLevel(serverPlayer).hasChunkAt(target.blockPosition());
            if (!LegacyRequestPolicy.canReadEntity(
                    serverPlayer.distanceToSqr(target), serverPlayer.entityInteractionRange(),
                    loaded, target.isRemoved(), targetable)) {
                return;
            }

            Integer mobGrowthTicks = null;
            List<MobEffectInstance> visibleEffects = List.of();
            if (request.providerIndices().contains(Jade15EntityRequestCodec.MOB_GROWTH_PROVIDER_INDEX)) {
                if (target instanceof AgeableMob ageable) {
                    mobGrowthTicks = LegacyEntityProviderPolicy.mobGrowthTicksFromAge(ageable.getAge());
                } else if (target instanceof Tadpole tadpole) {
                    mobGrowthTicks = LegacyEntityProviderPolicy.mobGrowthTicksFromTadpole(
                            LegacyEntityProviderPolicy.tadpoleTicksLeft(tadpole));
                }
            }
            if (request.providerIndices().contains(Jade15EntityRequestCodec.STATUS_EFFECTS_PROVIDER_INDEX)
                    && target instanceof LivingEntity living) {
                visibleEffects = living.getActiveEffects().stream()
                        .filter(MobEffectInstance::isVisible)
                        .toList();
            }

            // Jade 15.11.1's mob-growth and potion-effects providers are public and have no
            // permission gate. Unadvertised provider IDs are rejected by the codec.
            byte[] response = Jade15EntityResponseCodec.encode(
                    serverLevel(serverPlayer).registryAccess(), target.getId(), mobGrowthTicks, visibleEffects);
            serverPlayer.getBukkitEntity().sendPluginMessage(plugin, RECEIVE_DATA, response);
        } catch (Exception e) {
            if (plugin != null) {
                plugin.getLogger().log(Level.FINE, "Rejected malformed Jade 1.21.1 entity request from "
                        + player.getName(), e);
            }
        }
    }

    @Override
    protected void respondWithBlockData(ServerPlayer player, BlockRequestView request) {
        // The exact Jade 15.11.1 SyncData includes showDetails and fakeBlock. The response
        // location and provider value are based on authoritative server state, never those
        // client-controlled fields.
        BlockPos pos = request.hit().getBlockPos();
        boolean chunkLoaded = serverLevel(player).hasChunkAt(pos);
        if (!LegacyRequestPolicy.canReadBlock(
                pos.distToCenterSqr(player.position()), player.blockInteractionRange(), chunkLoaded)) {
            return;
        }
        BlockState state = serverLevel(player).getBlockState(pos);
        if (state.isAir()) {
            return;
        }

        byte[] encodedObjectName = null;
        BlockEntity blockEntity = serverLevel(player).getBlockEntity(pos);
        if (blockEntity instanceof Nameable nameable && nameable.hasCustomName()
                && request.providerIndices().contains(Jade15BlockRequestCodec.OBJECT_NAME_PROVIDER_INDEX)) {
            RegistryFriendlyByteBuf componentBuf = new RegistryFriendlyByteBuf(
                    Unpooled.buffer(), serverLevel(player).registryAccess());
            try {
                ComponentSerialization.STREAM_CODEC.encode(componentBuf, nameable.getDisplayName());
                encodedObjectName = new byte[componentBuf.readableBytes()];
                componentBuf.readBytes(encodedObjectName);
            } finally {
                componentBuf.release();
            }
        }

        byte[] payload = Jade15BlockResponseCodec.encode(
                serverLevel(player).registryAccess(), pos,
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), encodedObjectName);
        player.getBukkitEntity().sendPluginMessage(plugin, RECEIVE_DATA, payload);
    }

    /** Mirrors JadeBridge's modern targetability checks, using only the resolved server entity. */
    private static boolean canBeTarget(Entity target, ServerPlayer player) {
        if (target.isRemoved() || target.isSpectator() || target == player.getVehicle()) {
            return false;
        }
        if (target instanceof EnderDragon && !target.isPickable()) {
            return false;
        }
        return !(target.isInvisibleTo(player) && hasNoArmor(target));
    }

    private static boolean hasNoArmor(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return true;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.isArmor() && living.hasItemInSlot(slot)) {
                return false;
            }
        }
        return true;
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
