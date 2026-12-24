package com.darkspirit69.jadebridge.legacy;

import java.util.UUID;

/** Shared {@code jade:server_handshake} channel gate state for the 1.21.4+ adapters. */
public class LegacyJoinHandshakeRegistryCore {
    public static final String SERVER_HANDSHAKE_CHANNEL = "jade:server_handshake";
    private final JoinChannelHandshakeState state = new JoinChannelHandshakeState();

    protected LegacyJoinHandshakeRegistryCore() {
    }

    /** Live completed handshakes; forwarded to the shared state. */
    public int activeCount() {
        return state.activeCount();
    }

    public boolean onJoin(UUID playerId, boolean channelIsListening) {
        return state.onJoin(playerId, channelIsListening);
    }

    public boolean onChannelRegistered(UUID playerId, String channel) {
        return state.onChannelRegistered(playerId, channel, SERVER_HANDSHAKE_CHANNEL);
    }

    public boolean isHandshaken(UUID playerId) {
        return state.isHandshaken(playerId);
    }

    /** Releases a failed one-shot claim so the next event retries (C10 F3). */
    public void unmarkHandshaken(UUID playerId) {
        state.unmarkHandshaken(playerId);
    }

    public boolean isPending(UUID playerId) {
        return state.isPending(playerId);
    }

    public void onQuit(UUID playerId) {
        state.onQuit(playerId);
    }

    public void clear() {
        state.clear();
    }
}
