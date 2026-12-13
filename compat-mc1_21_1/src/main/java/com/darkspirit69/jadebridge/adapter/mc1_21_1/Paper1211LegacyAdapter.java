package com.darkspirit69.jadebridge.adapter.mc1_21_1;

import com.darkspirit69.jadebridge.legacy.Jade15ServerPingCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol.Jade15BlockRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol.Jade15BlockResponseCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol.LegacyHandshakeRegistry;
import com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol.LegacyRequestPolicy;
import com.darkspirit69.jadebridge.universal.JadeAdapter;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.Messenger;

/**
 * Experimental Paper 1.21.1 / Java 21 adapter. It is reflectively selectable only for
 * that exact Paper/Java combination, but is not release-ready until runtime mappings
 * and Jade client behavior are tested. Implements Jade 15.11.1 server_ping_v1 and the
 * core jade:object_name block-data path.
 */
public final class Paper1211LegacyAdapter implements JadeAdapter, Listener, PluginMessageListener {
    private static final String SERVER_PING = LegacyHandshakeRegistry.SERVER_PING_CHANNEL;
    private static final String REQUEST_BLOCK = "jade:request_block";
    private static final String RECEIVE_DATA = "jade:receive_data";

    private final LegacyHandshakeRegistry handshakes = new LegacyHandshakeRegistry();
    private final LegacyRequestPolicy requestPolicy = new LegacyRequestPolicy();
    private JavaPlugin plugin;

    @Override
    public void enable(JavaPlugin plugin) {
        this.plugin = plugin;
        Messenger messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, SERVER_PING);
        messenger.registerOutgoingPluginChannel(plugin, RECEIVE_DATA);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_BLOCK, this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (Player player : Bukkit.getOnlinePlayers()) {
            sendServerPingIfRegistered(player);
        }
        plugin.getLogger().warning("Experimental Paper 1.21.1/Jade 15.11.1 adapter active; runtime compatibility is not yet verified.");
    }

    @Override
    public void disable() {
        JavaPlugin active = plugin;
        if (active == null) {
            return;
        }
        Bukkit.getMessenger().unregisterIncomingPluginChannel(active, REQUEST_BLOCK, this);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(active, SERVER_PING);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(active, RECEIVE_DATA);
        org.bukkit.event.HandlerList.unregisterAll(this);
        handshakes.clear();
        requestPolicy.clear();
        plugin = null;
        active.getLogger().info("Paper 1.21.1 legacy adapter stopped.");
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
        byte[] ping = Jade15ServerPingCodec.encode(new Jade15ServerPingCodec.ServerPing(
                "", List.of(), List.of(Jade15BlockResponseCodec.OBJECT_NAME_PROVIDER_ID), List.of()));
        player.sendPluginMessage(plugin, SERVER_PING, ping);
        plugin.getLogger().info("Sent Jade 15.11.1 server_ping_v1 to " + player.getName());
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] bytes) {
        if (!REQUEST_BLOCK.equals(channel) || plugin == null) {
            return;
        }
        if (!Bukkit.isPrimaryThread()) {
            byte[] copy = bytes.clone();
            Bukkit.getScheduler().runTask(plugin, () -> handleBlockRequest(player, copy));
            return;
        }
        handleBlockRequest(player, bytes);
    }

    private void handleBlockRequest(Player player, byte[] bytes) {
        UUID playerId = player.getUniqueId();
        boolean receiveReady = player.getListeningPluginChannels().contains(RECEIVE_DATA);
        if (plugin == null || !requestPolicy.admit(
                playerId, bytes.length, handshakes.isHandshaken(playerId), receiveReady, System.currentTimeMillis())) {
            return;
        }

        ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
        try {
            Jade15BlockRequestCodec.Request request = Jade15BlockRequestCodec.decode(
                    bytes, serverPlayer.serverLevel().registryAccess());
            respondWithBlockData(serverPlayer, request);
        } catch (Exception e) {
            plugin.getLogger().log(Level.FINE, "Rejected malformed Jade 1.21.1 block request from "
                    + player.getName(), e);
        }
    }

    private void respondWithBlockData(ServerPlayer player, Jade15BlockRequestCodec.Request request) {
        // The exact Jade 15.11.1 SyncData includes showDetails and fakeBlock. The response
        // location and provider value are based on authoritative server state, never those
        // client-controlled fields.
        BlockPos pos = request.hit().getBlockPos();
        boolean chunkLoaded = player.serverLevel().hasChunkAt(pos);
        if (!LegacyRequestPolicy.canReadBlock(
                pos.distToCenterSqr(player.position()), player.blockInteractionRange(), chunkLoaded)) {
            return;
        }
        BlockState state = player.serverLevel().getBlockState(pos);
        if (state.isAir()) {
            return;
        }

        byte[] encodedObjectName = null;
        BlockEntity blockEntity = player.serverLevel().getBlockEntity(pos);
        if (blockEntity instanceof Nameable nameable && nameable.hasCustomName()
                && request.providerIndices().contains(Jade15BlockRequestCodec.OBJECT_NAME_PROVIDER_INDEX)) {
            RegistryFriendlyByteBuf componentBuf = new RegistryFriendlyByteBuf(
                    Unpooled.buffer(), player.serverLevel().registryAccess());
            try {
                ComponentSerialization.STREAM_CODEC.encode(componentBuf, nameable.getDisplayName());
                encodedObjectName = new byte[componentBuf.readableBytes()];
                componentBuf.readBytes(encodedObjectName);
            } finally {
                componentBuf.release();
            }
        }

        byte[] payload = Jade15BlockResponseCodec.encode(
                player.serverLevel().registryAccess(), pos,
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), encodedObjectName);
        player.getBukkitEntity().sendPluginMessage(plugin, RECEIVE_DATA, payload);
    }
}
