package com.darkspirit69.jadebridge.legacy;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** One-shot response gate for Jade's legacy server-ping channel-registration handshake. */
public final class RegisteredChannelHandshakeState {
    private final Set<UUID> handshaken = ConcurrentHashMap.newKeySet();

    /** Live completed pings — the honest per-era session count. */
    public int activeCount() {
        return handshaken.size();
    }

    public boolean onChannelRegistered(UUID playerId, String channel, String expectedChannel,
                                        boolean channelIsListening) {
        if (playerId == null || channel == null || expectedChannel == null
                || !expectedChannel.equals(channel) || !channelIsListening) {
            return false;
        }
        return handshaken.add(playerId);
    }

    public boolean isHandshaken(UUID playerId) {
        return playerId != null && handshaken.contains(playerId);
    }

    public void onQuit(UUID playerId) {
        if (playerId != null) {
            handshaken.remove(playerId);
        }
    }

    public void clear() {
        handshaken.clear();
    }
}
