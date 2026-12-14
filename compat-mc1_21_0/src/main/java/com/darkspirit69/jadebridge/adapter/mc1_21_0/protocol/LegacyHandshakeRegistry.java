package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Tracks players for whom the legacy Jade server ping was actually sent. */
public final class LegacyHandshakeRegistry {
    public static final String SERVER_PING_CHANNEL = "jade:server_ping_v1";
    private final Set<UUID> handshaken = ConcurrentHashMap.newKeySet();

    /** Returns true once per session, and only after the client registers the server-ping channel. */
    public boolean onChannelRegistered(UUID playerId, String channel, boolean channelIsListening) {
        if (playerId == null || !SERVER_PING_CHANNEL.equals(channel) || !channelIsListening) {
            return false;
        }
        return handshaken.add(playerId);
    }

    public boolean isHandshaken(UUID playerId) {
        return handshaken.contains(playerId);
    }

    public void onQuit(UUID playerId) {
        handshaken.remove(playerId);
    }

    public void clear() {
        handshaken.clear();
    }
}
