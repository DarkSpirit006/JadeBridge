package com.darkspirit69.jadebridge.adapter.mc1_21_11.protocol;

import com.darkspirit69.jadebridge.legacy.JoinChannelHandshakeState;
import java.util.UUID;

/** Jade server_handshake channel gate; protocol serialization remains version-specific. */
public final class LegacyHandshakeRegistry {
    public static final String SERVER_HANDSHAKE_CHANNEL = "jade:server_handshake";
    private final JoinChannelHandshakeState state = new JoinChannelHandshakeState();

    public boolean onJoin(UUID playerId, boolean channelIsListening) {
        return state.onJoin(playerId, channelIsListening);
    }

    public boolean onChannelRegistered(UUID playerId, String channel) {
        return state.onChannelRegistered(playerId, channel, SERVER_HANDSHAKE_CHANNEL);
    }

    public boolean isHandshaken(UUID playerId) {
        return state.isHandshaken(playerId);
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
