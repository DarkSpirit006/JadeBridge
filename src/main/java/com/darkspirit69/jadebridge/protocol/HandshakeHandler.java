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
            com.darkspirit69.jadebridge.universal.StageLog.failure(plugin, "player handshake FAILED",
                    "dropped handshake from " + player.getName() + " (" + bytes.length
                            + " bytes; allowed 1.." + JadeProtocol.MAX_INCOMING_SIZE + ")", null);
            return;
        }
        // The era's client→server handshake input — the "PING received" stage
        // line of the join checklist (ping eras have no client input; their
        // stage is the server-side push instead).
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, settings.isDebug(),
                "player PING received",
                "channel=" + JadeProtocol.CHANNEL_CLIENT_HANDSHAKE + ", player=" + player.getName()
                        + ", bytes=" + bytes.length);
        String version = readVersion(bytes);
        if (version == null) {
            if (settings.isDebug()) {
                plugin.getLogger().warning("Malformed handshake from " + player.getName());
            }
            com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, settings.isDebug(),
                    "player handshake FAILED",
                    "malformed handshake from " + player.getName() + " (unreadable protocol version)");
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
            com.darkspirit69.jadebridge.universal.StageLog.failure(plugin, "player handshake FAILED",
                    "protocol mismatch from " + player.getName() + ": client=" + version
                            + ", server expects=" + expectedProtocol
                            + " (jade.protocolMismatch message sent)", null);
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
            com.darkspirit69.jadebridge.universal.StageLog.failure(plugin, "player handshake FAILED",
                    "rejected from " + player.getName()
                            + ": shearable registry snapshot is not ready (retry on next join)", null);
            return;
        }

        sessions.establish(player.getUniqueId(), version, settings);
        byte[] body = ServerHandshake.encode(
                settings.configOverrides(),
                shearableSnapshot.blockIds(),
                providers.blockProviderIds(),
                providers.entityProviderIds());
        if (player.getListeningPluginChannels().contains(JadeProtocol.CHANNEL_SERVER_HANDSHAKE)) {
            try {
                sendReply(player, body);
            } catch (RuntimeException | LinkageError e) {
                // Defer + one delayed retry: a send failure inside the event
                // handler must not strand the one-shot handshake (C10 F3).
                pendingReplies.defer(player.getUniqueId(), body);
                com.darkspirit69.jadebridge.universal.StageLog.failure(plugin, "player handshake FAILED",
                        "direct reply send to " + player.getName() + " threw (" + e
                                + "); one retry scheduled", e);
                scheduleFlushRetry(player);
                return;
            }
            com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, settings.isDebug(),
                    "player handshake COMPLETED",
                    "protocol=" + version + ", player=" + player.getName()
                            + ", path=direct (channel already registered)");
            if (settings.isDebug()) {
                plugin.getLogger().info("Jade handshake with " + player.getName() + " (protocol " + version + ")");
            }
        } else {
            pendingReplies.defer(player.getUniqueId(), body);
            com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, settings.isDebug(),
                    "player handshake HELD",
                    "protocol=" + version + ", player=" + player.getName()
                            + ", reason=jade:server_handshake not registered yet"
                            + " (flushes on PlayerRegisterChannelEvent)");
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
        flushPendingReply(player, true);
    }

    private void flushPendingReply(Player player, boolean allowRetry) {
        byte[] body = pendingReplies.poll(player.getUniqueId());
        if (body == null) {
            return;
        }
        try {
            sendReply(player, body);
        } catch (RuntimeException | LinkageError e) {
            // Re-defer and retry once: the client never retries its handshake,
            // so losing this reply would kill the session (C10 Part 2, F3).
            pendingReplies.defer(player.getUniqueId(), body);
            com.darkspirit69.jadebridge.universal.StageLog.failure(plugin, "player handshake FAILED",
                    "held reply flush to " + player.getName() + " threw (" + e + ")"
                            + (allowRetry ? "; one retry scheduled" : "; no retry left"), e);
            if (allowRetry) {
                scheduleFlushRetry(player);
            }
            return;
        }
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, settings.isDebug(),
                "player handshake COMPLETED",
                "protocol=" + JadeProtocol.protocolVersion() + ", player=" + player.getName()
                        + ", path=flushed-after-register");
        if (settings.isDebug()) {
            plugin.getLogger().info("Flushed pending server handshake to " + player.getName());
        }
    }

    /** One delayed, Folia-safe flush retry after a failed send; never loops. */
    private void scheduleFlushRetry(Player player) {
        try {
            player.getScheduler().run(plugin, task -> {
                if (player.isOnline()) {
                    flushPendingReply(player, false);
                }
            }, null);
        } catch (RuntimeException | LinkageError e) {
            com.darkspirit69.jadebridge.universal.StageLog.failure(plugin, "player handshake FAILED",
                    "flush retry could not be scheduled for " + player.getName(), e);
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
