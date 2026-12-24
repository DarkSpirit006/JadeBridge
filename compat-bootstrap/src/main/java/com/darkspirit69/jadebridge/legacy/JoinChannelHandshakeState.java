package com.darkspirit69.jadebridge.legacy;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Join/channel-order handshake state used by Jade 17+ protocol adapters.
 * The channel-registration event remains authoritative when the player snapshot lags.
 */
public final class JoinChannelHandshakeState {
    private final Set<UUID> joined = new HashSet<>();
    private final Set<UUID> handshaken = new HashSet<>();
    private final Set<UUID> pending = new HashSet<>();

    /** Live completed handshakes — the honest per-era session count. */
    public synchronized int activeCount() {
        return handshaken.size();
    }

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

    public synchronized boolean onChannelRegistered(UUID playerId, String channel, String expectedChannel) {
        if (playerId == null || channel == null || expectedChannel == null
                || !expectedChannel.equals(channel) || !joined.contains(playerId)) {
            return false;
        }
        pending.remove(playerId);
        return handshaken.add(playerId);
    }

    public synchronized boolean isHandshaken(UUID playerId) {
        return playerId != null && handshaken.contains(playerId);
    }

    /**
     * Releases the one-shot claim after a FAILED send so the next join or
     * channel-register event can retry. Jade never retries its handshake, so a
     * send that throws inside the event handler must not strand the session
     * (C10 Part 2, F3).
     */
    public synchronized void unmarkHandshaken(UUID playerId) {
        if (playerId != null) {
            handshaken.remove(playerId);
        }
    }

    public synchronized boolean isPending(UUID playerId) {
        return playerId != null && pending.contains(playerId);
    }

    public synchronized void onQuit(UUID playerId) {
        if (playerId == null) {
            return;
        }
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
