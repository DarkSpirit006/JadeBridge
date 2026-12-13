package com.darkspirit69.jadebridge.adapter.mc1_21_3;

import com.darkspirit69.jadebridge.adapter.mc1_21_3.protocol.Jade16EntityRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_3.protocol.Jade16EntityResponseCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_3.protocol.LegacyEntityProviderPolicy;
import com.darkspirit69.jadebridge.adapter.mc1_21_3.protocol.LegacyHandshakeRegistry;
import com.darkspirit69.jadebridge.adapter.mc1_21_3.protocol.LegacyRequestPolicy;
import com.darkspirit69.jadebridge.legacy.Jade16ServerPingCodec;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.animal.frog.Tadpole;
import net.minecraft.world.effect.MobEffectInstance;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.plugin.messaging.Messenger;

/**
 * Dormant Paper 1.21.3/Jade 16.0.4 adapter prototype. This class is deliberately not
 * referenced by AdapterSelector and is not packaged in the experimental JAR. Do not
 * enable or advertise its providers until a matching Paper runtime smoke passes.
 */
public final class Paper1213LegacyAdapterPrototype implements Listener, PluginMessageListener {
    private static final String SERVER_PING = LegacyHandshakeRegistry.SERVER_PING_CHANNEL;
    private static final String REQUEST_ENTITY = "jade:request_entity";
    private static final String RECEIVE_DATA = "jade:receive_data";
    private static final List<String> ENTITY_PROVIDERS = List.of(
            Jade16EntityResponseCodec.MOB_GROWTH_PROVIDER_ID,
            Jade16EntityResponseCodec.STATUS_EFFECTS_PROVIDER_ID);

    private final LegacyHandshakeRegistry handshakes = new LegacyHandshakeRegistry();
    private final LegacyRequestPolicy requestPolicy = new LegacyRequestPolicy();
    private JavaPlugin plugin;

    void enablePrototype(JavaPlugin plugin) {
        this.plugin = plugin;
        Messenger messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, SERVER_PING);
        messenger.registerOutgoingPluginChannel(plugin, RECEIVE_DATA);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_ENTITY, this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (Player player : Bukkit.getOnlinePlayers()) {
            sendServerPingIfRegistered(player);
        }
        plugin.getLogger().warning("Dormant Paper 1.21.3 Jade 16.0.4 adapter prototype enabled; not runtime-qualified.");
    }

    void disablePrototype() {
        JavaPlugin active = plugin;
        if (active == null) {
            return;
        }
        Bukkit.getMessenger().unregisterIncomingPluginChannel(active, REQUEST_ENTITY, this);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(active, SERVER_PING);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(active, RECEIVE_DATA);
        org.bukkit.event.HandlerList.unregisterAll(this);
        handshakes.clear();
        requestPolicy.clear();
        plugin = null;
        active.getLogger().info("Dormant Paper 1.21.3 adapter prototype stopped.");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        sendServerPingIfRegistered(event.getPlayer());
    }

    @EventHandler
    public void onChannelRegistered(PlayerRegisterChannelEvent event) {
        if (SERVER_PING.equals(event.getChannel())) {
            sendServerPingIfRegistered(event.getPlayer());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        handshakes.onQuit(event.getPlayer().getUniqueId());
        requestPolicy.onQuit(event.getPlayer().getUniqueId());
    }

    private void sendServerPingIfRegistered(Player player) {
        if (plugin == null || !handshakes.onChannelRegistered(
                player.getUniqueId(), SERVER_PING, player.getListeningPluginChannels().contains(SERVER_PING))) {
            return;
        }
        Jade16ServerPingCodec.ServerPing packet = new Jade16ServerPingCodec.ServerPing(
                Map.of(), List.of(), List.of(), ENTITY_PROVIDERS);
        player.sendPluginMessage(plugin, SERVER_PING, Jade16ServerPingCodec.encode(packet));
        plugin.getLogger().info("Prototype sent Jade 16.0.4 server_ping_v1 to " + player.getName());
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] bytes) {
        JavaPlugin active = plugin;
        if (active == null || !REQUEST_ENTITY.equals(channel)) {
            return;
        }
        byte[] copy = bytes.clone();
        Runnable handler = () -> handleEntityRequest(player, copy);
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(active, handler);
            return;
        }
        handler.run();
    }

    private void handleEntityRequest(Player player, byte[] bytes) {
        UUID playerId = player.getUniqueId();
        boolean receiveReady = player.getListeningPluginChannels().contains(RECEIVE_DATA);
        if (plugin == null || !requestPolicy.admitEntity(
                playerId, bytes.length, handshakes.isHandshaken(playerId), receiveReady, System.currentTimeMillis())) {
            return;
        }

        try {
            ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
            Jade16EntityRequestCodec.Request request = Jade16EntityRequestCodec.decode(
                    bytes, serverPlayer.serverLevel().registryAccess());
            Entity target = serverPlayer.serverLevel().getEntity(request.entityId());
            if (target == null) {
                return;
            }
            boolean targetable = target != serverPlayer && canBeTarget(target, serverPlayer);
            boolean loaded = serverPlayer.serverLevel().hasChunkAt(target.blockPosition());
            if (!LegacyRequestPolicy.canReadEntity(serverPlayer.distanceToSqr(target),
                    serverPlayer.entityInteractionRange(), loaded, target.isRemoved(), targetable)) {
                return;
            }

            Integer growthTicks = null;
            List<MobEffectInstance> visibleEffects = List.of();
            if (request.providerIndices().contains(Jade16EntityRequestCodec.MOB_GROWTH_PROVIDER_INDEX)) {
                if (target instanceof AgeableMob ageable) {
                    growthTicks = LegacyEntityProviderPolicy.mobGrowthTicksFromAge(ageable.getAge());
                } else if (target instanceof Tadpole tadpole) {
                    growthTicks = LegacyEntityProviderPolicy.mobGrowthTicksFromTadpole(
                            LegacyEntityProviderPolicy.tadpoleTicksLeft(tadpole));
                }
            }
            if (request.providerIndices().contains(Jade16EntityRequestCodec.STATUS_EFFECTS_PROVIDER_INDEX)
                    && target instanceof LivingEntity living) {
                visibleEffects = living.getActiveEffects().stream().filter(MobEffectInstance::isVisible).toList();
            }

            RegistryAccess registryAccess = serverPlayer.serverLevel().registryAccess();
            byte[] response = Jade16EntityResponseCodec.encode(
                    registryAccess, target.getId(), growthTicks, visibleEffects);
            serverPlayer.getBukkitEntity().sendPluginMessage(plugin, RECEIVE_DATA, response);
        } catch (Exception e) {
            if (plugin != null) {
                plugin.getLogger().log(Level.FINE,
                        "Rejected malformed Jade 16.0.4 entity request from " + player.getName(), e);
            }
        }
    }

    private static boolean canBeTarget(Entity target, ServerPlayer player) {
        if (target.isRemoved() || target.isSpectator() || target == player.getVehicle()) {
            return false;
        }
        if (target instanceof EnderDragon && !target.isPickable()) {
            return false;
        }
        if (!(target instanceof LivingEntity living)) {
            return !target.isInvisibleTo(player);
        }
        if (!target.isInvisibleTo(player)) {
            return true;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.isArmor() && living.hasItemInSlot(slot)) {
                return true;
            }
        }
        return false;
    }
}
