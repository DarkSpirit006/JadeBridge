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

    /**
     * Releases the one-shot claim after a FAILED send so the next join or
     * channel-register event can retry. Jade never retries its handshake, so a
     * send that throws inside the event handler must not strand the session
     * (C10 Part 2, F3).
     */
    public void unmarkHandshaken(UUID playerId) {
        if (playerId != null) {
            handshaken.remove(playerId);
        }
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
