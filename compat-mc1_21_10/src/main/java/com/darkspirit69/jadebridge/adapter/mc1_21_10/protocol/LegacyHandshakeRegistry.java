package com.darkspirit69.jadebridge.adapter.mc1_21_10.protocol;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Tracks sent and channel-registration-pending Jade handshakes per player session. */
public final class LegacyHandshakeRegistry {
    public static final String SERVER_HANDSHAKE_CHANNEL = "jade:server_handshake";
    private final Set<UUID> joined = new HashSet<>();
    private final Set<UUID> handshaken = new HashSet<>();
    private final Set<UUID> pending = new HashSet<>();

    /** Records a join; returns true when the channel is already registered and a reply can be sent. */
    public synchronized boolean onJoin(UUID playerId, boolean channelIsListening) {
        if (playerId == null) {
            return false;
        }
        joined.add(playerId);
        if (handshaken.contains(playerId)) {
            return false;
        }
        if (!channelIsListening) {
            pending.add(playerId);
            return false;
        }
        pending.remove(playerId);
        return handshaken.add(playerId);
    }

    /** The Bukkit registration event is authoritative, even if the listening-channel snapshot lags. */
    public synchronized boolean onChannelRegistered(UUID playerId, String channel) {
        if (playerId == null || !SERVER_HANDSHAKE_CHANNEL.equals(channel) || !joined.contains(playerId)) {
            return false;
        }
        pending.remove(playerId);
        return handshaken.add(playerId);
    }

    public synchronized boolean isHandshaken(UUID playerId) {
        return handshaken.contains(playerId);
    }

    public synchronized boolean isPending(UUID playerId) {
        return pending.contains(playerId);
    }

    public synchronized void onQuit(UUID playerId) {
        joined.remove(playerId);
        handshaken.remove(playerId);
        pending.remove(playerId);
    }

    public synchronized void clear() {
        joined.clear();
        handshaken.clear();
        pending.clear();
    }
}
