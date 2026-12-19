package com.darkspirit69.jadebridge.adapter.mc1_21_6;

import com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol.LegacyPingHandshakeRegistry;
import com.darkspirit69.jadebridge.legacy.Jade16ServerPingCodec;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.Messenger;

/**
 * Shared ping-channel lifecycle for the 1.21.1/1.21.3 adapters: the Jade 15/16 era
 * announces itself over the server_ping_v1 channel instead of server_handshake. The
 * request channels, target checks, and responses stay inherited from Paper1216Adapter;
 * only the outgoing ping encoding differs per era (Jade16ServerPingCodec by default).
 */
public abstract class Paper1216PingAdapter extends Paper1216Adapter {
    protected static final String SERVER_PING = LegacyPingHandshakeRegistry.SERVER_PING_CHANNEL;

    private final LegacyPingHandshakeRegistry pingHandshakes = new LegacyPingHandshakeRegistry();

    @Override
    public void enable(JavaPlugin plugin) {
        this.plugin = plugin;
        Messenger messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, SERVER_PING);
        messenger.registerOutgoingPluginChannel(plugin, RECEIVE_DATA);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_BLOCK, this);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_ENTITY, this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (Player player : Bukkit.getOnlinePlayers()) {
            sendServerPingIfRegistered(player);
        }
        logEnable(plugin);
    }

    /** Enable-time log line; the 1.21.3 default is the standard registration line. */
    protected void logEnable(JavaPlugin plugin) {
        plugin.getLogger().info(adapterLabel() + " adapter registered; block " + blockSummary()
                + " and entity mob_growth/potion_effects enabled.");
    }

    @Override
    public void disable() {
        JavaPlugin active = plugin;
        if (active == null) {
            return;
        }
        Messenger messenger = Bukkit.getMessenger();
        messenger.unregisterIncomingPluginChannel(active, REQUEST_BLOCK, this);
        messenger.unregisterIncomingPluginChannel(active, REQUEST_ENTITY, this);
        messenger.unregisterOutgoingPluginChannel(active, SERVER_PING);
        messenger.unregisterOutgoingPluginChannel(active, RECEIVE_DATA);
        org.bukkit.event.HandlerList.unregisterAll(this);
        pingHandshakes.clear();
        handshakes.clear();
        requestPolicy.clear();
        plugin = null;
        logDisable(active);
    }

    /** Disable-time log line; the 1.21.3 default is the standard shutdown line. */
    protected void logDisable(JavaPlugin active) {
        active.getLogger().info(adapterLabel() + " adapter stopped; channels and listeners unregistered.");
    }

    @Override
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
        sendServerPingIfRegistered(event.getPlayer());
    }

    @Override
    public void onChannelRegistered(org.bukkit.event.player.PlayerRegisterChannelEvent event) {
        if (SERVER_PING.equals(event.getChannel())) {
            sendServerPingIfRegistered(event.getPlayer());
        }
    }

    @Override
    protected boolean isHandshaken(java.util.UUID playerId) {
        return pingHandshakes.isHandshaken(playerId);
    }

    @Override
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        pingHandshakes.onQuit(event.getPlayer().getUniqueId());
        super.onQuit(event);
    }

    protected void sendServerPingIfRegistered(Player player) {
        if (plugin == null || !pingHandshakes.onChannelRegistered(
                player.getUniqueId(), SERVER_PING, player.getListeningPluginChannels().contains(SERVER_PING))) {
            return;
        }
        byte[] ping = encodeServerPing();
        player.sendPluginMessage(plugin, SERVER_PING, ping);
        plugin.getLogger().info("Sent Jade " + jadeVersionLabel() + " server_ping_v1 to " + player.getName());
    }

    /** Encodes the era's server_ping payload; the 1.21.3 default uses the Jade 16 codec. */
    protected byte[] encodeServerPing() {
        return Jade16ServerPingCodec.encode(new Jade16ServerPingCodec.ServerPing(
                Map.of(), List.of(), blockProviderIds(), entityProviderIds()));
    }
}
