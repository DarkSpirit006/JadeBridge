package com.darkspirit69.jadebridge.protocol;

import com.darkspirit69.jadebridge.JadeProtocol;
import com.darkspirit69.jadebridge.Settings;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;

/**
 * Single entry point for all {@code jade:*} plugin messages. Handlers run on the
 * player's region thread on Folia (the server thread on Paper) and may read the
 * player directly; target reads are ownership-checked in the request handlers.
 */
public final class JadeMessageListener implements PluginMessageListener, Listener {

    private final Settings settings;
    private final HandshakeHandler handshake;
    private final BlockRequestHandler blockRequests;
    private final EntityRequestHandler entityRequests;
    private final org.bukkit.plugin.Plugin plugin;

    public JadeMessageListener(
            org.bukkit.plugin.Plugin plugin,
            Settings settings,
            HandshakeHandler handshake,
            BlockRequestHandler blockRequests,
            EntityRequestHandler entityRequests) {
        this.plugin = plugin;
        this.settings = settings;
        this.handshake = handshake;
        this.blockRequests = blockRequests;
        this.entityRequests = entityRequests;
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] bytes) {
        if (!settings.isEnabled()) {
            return;
        }
        switch (channel) {
            case JadeProtocol.CHANNEL_CLIENT_HANDSHAKE -> handshake.handle(player, bytes);
            case JadeProtocol.CHANNEL_REQUEST_BLOCK -> blockRequests.handle(player, bytes);
            case JadeProtocol.CHANNEL_REQUEST_ENTITY -> entityRequests.handle(player, bytes);
            default -> {
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        // Join-stage instrumentation (C10 Part 1): identical line on every era.
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, settings.isDebug(),
                "player JOIN received",
                "name=" + event.getPlayer().getName() + ", listening channels="
                        + event.getPlayer().getListeningPluginChannels());
    }

    @EventHandler
    public void onChannelRegister(PlayerRegisterChannelEvent event) {
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, settings.isDebug(),
                "player CHANNEL_REGISTER received",
                "channel=" + event.getChannel() + ", player=" + event.getPlayer().getName());
        if (JadeProtocol.CHANNEL_SERVER_HANDSHAKE.equals(event.getChannel())) {
            handshake.flushPendingReply(event.getPlayer());
        }
        if (settings.isDebug() && JadeProtocol.CHANNEL_RECEIVE_DATA.equals(event.getChannel())) {
            plugin.getLogger().info("Jade client detected: " + event.getPlayer().getName());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        handshake.discardPendingReply(event.getPlayer().getUniqueId());
    }
}
