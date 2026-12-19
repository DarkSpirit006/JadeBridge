package com.darkspirit69.jadebridge.protocol;

import com.darkspirit69.jadebridge.JadeProtocol;
import com.darkspirit69.jadebridge.Settings;
import com.darkspirit69.jadebridge.provider.ProviderRegistry;
import com.darkspirit69.jadebridge.session.SessionManager;
import com.darkspirit69.jadebridge.shearable.ShearableState;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Handles {@code jade:client_handshake}: validate the protocol version, remember
 * the session and answer with {@code jade:server_handshake} (config overrides,
 * shearable blocks, provider ids).
 *
 * The Jade client sends its handshake once, without retrying, and it can arrive
 * before the client's {@code minecraft:register} does. Bukkit silently drops
 * plugin messages to channels the receiving player has not registered, so in
 * that order the reply is held back and flushed as soon as the channel shows up.
 */
public final class HandshakeHandler {

    private final Plugin plugin;
    private final Settings settings;
    private final ProviderRegistry providers;
    private final SessionManager sessions;
    private final ShearableState shearables;
    private final HandshakeDeferral pendingReplies = new HandshakeDeferral();

    public HandshakeHandler(Plugin plugin, Settings settings, ProviderRegistry providers,
            SessionManager sessions, ShearableState shearables) {
        this.plugin = plugin;
        this.settings = settings;
        this.providers = providers;
        this.sessions = sessions;
        this.shearables = java.util.Objects.requireNonNull(shearables, "shearables");
    }

    public void handle(Player player, byte[] bytes) {
        if (bytes.length == 0 || bytes.length > JadeProtocol.MAX_INCOMING_SIZE) {
            return;
        }
        String version = readVersion(bytes);
        if (version == null) {
            if (settings.isDebug()) {
                plugin.getLogger().warning("Malformed handshake from " + player.getName());
            }
            return;
        }

        String expectedProtocol = JadeProtocol.protocolVersion();
        if (expectedProtocol == null) {
            // 1.21–1.21.3 Jade clients use server_ping_v1 and never send this
            // handshake. Do not mistake that legacy path for a protocol mismatch.
            return;
        }
        if (!expectedProtocol.equals(version)) {
            // same message and channel Jade's server sends, so the client translates it
            ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
            serverPlayer.sendSystemMessage(
                    Component.translatable("jade.protocolMismatch", "JadeBridge " + plugin.getDescription().getVersion()),
                    false);
            return;
        }

        ShearableState.Snapshot shearableSnapshot = shearables.snapshot();
        if (!shearableSnapshot.valid()) {
            // Never turn an unfinished/failed registry collection into a valid empty
            // shearable list: Jade sends its handshake once and would keep that state.
            if (settings.isDebug()) {
                plugin.getLogger().warning("Rejected Jade handshake from " + player.getName()
                        + ": shearable registry snapshot is not ready");
            }
            return;
        }

        sessions.establish(player.getUniqueId(), version, settings);
        byte[] body = ServerHandshake.encode(
                settings.configOverrides(),
                shearableSnapshot.blockIds(),
                providers.blockProviderIds(),
                providers.entityProviderIds());
        if (player.getListeningPluginChannels().contains(JadeProtocol.CHANNEL_SERVER_HANDSHAKE)) {
            sendReply(player, body);
            if (settings.isDebug()) {
                plugin.getLogger().info("Jade handshake with " + player.getName() + " (protocol " + version + ")");
            }
        } else {
            pendingReplies.defer(player.getUniqueId(), body);
            if (settings.isDebug()) {
                plugin.getLogger().info("Jade handshake with " + player.getName() + " (protocol " + version
                        + "); reply held until the channel is registered");
            }
        }
    }

    /**
     * Called when the player registers {@code jade:server_handshake}, which is the
     * earliest moment a reply can actually reach them.
     */
    public void flushPendingReply(Player player) {
        byte[] body = pendingReplies.poll(player.getUniqueId());
        if (body == null) {
            return;
        }
        sendReply(player, body);
        if (settings.isDebug()) {
            plugin.getLogger().info("Flushed pending server handshake to " + player.getName());
        }
    }

    public void discardPendingReply(UUID playerId) {
        pendingReplies.discard(playerId);
    }

    private void sendReply(Player player, byte[] body) {
        player.sendPluginMessage(plugin, JadeProtocol.CHANNEL_SERVER_HANDSHAKE, body);
    }

    private static String readVersion(byte[] bytes) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes));
        try {
            return buf.readUtf(16);
        } catch (Exception e) {
            return null;
        } finally {
            buf.release();
        }
    }
}
