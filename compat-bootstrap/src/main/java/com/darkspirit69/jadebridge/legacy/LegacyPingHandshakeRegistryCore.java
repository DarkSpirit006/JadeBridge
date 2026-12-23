package com.darkspirit69.jadebridge.legacy;

import java.util.UUID;

/** Shared {@code jade:server_ping_v1} channel gate state for the pre-1.21.4 adapters. */
public class LegacyPingHandshakeRegistryCore {
    public static final String SERVER_PING_CHANNEL = "jade:server_ping_v1";
    private final RegisteredChannelHandshakeState state = new RegisteredChannelHandshakeState();

    protected LegacyPingHandshakeRegistryCore() {
    }

    /** Live completed handshakes; forwarded to the shared state. */
    public int activeCount() {
        return state.activeCount();
    }

    public boolean onChannelRegistered(UUID playerId, String channel, boolean channelIsListening) {
        return state.onChannelRegistered(playerId, channel, SERVER_PING_CHANNEL, channelIsListening);
    }

    public boolean isHandshaken(UUID playerId) {
        return state.isHandshaken(playerId);
    }

    /** Releases a failed one-shot claim so the next event retries (C10 F3). */
    public void unmarkHandshaken(UUID playerId) {
        state.unmarkHandshaken(playerId);
    }

    public void onQuit(UUID playerId) {
        state.onQuit(playerId);
    }

    public void clear() {
        state.clear();
    }
}
