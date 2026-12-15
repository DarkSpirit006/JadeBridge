package com.darkspirit69.jadebridge.adapter.mc1_21_3.protocol;

import com.darkspirit69.jadebridge.legacy.RegisteredChannelHandshakeState;
import java.util.UUID;

/** Jade server_ping_v1 channel gate; shared state mechanics, version-local wire channel. */
public final class LegacyHandshakeRegistry {
    public static final String SERVER_PING_CHANNEL = "jade:server_ping_v1";
    private final RegisteredChannelHandshakeState state = new RegisteredChannelHandshakeState();

    public boolean onChannelRegistered(UUID playerId, String channel, boolean channelIsListening) {
        return state.onChannelRegistered(playerId, channel, SERVER_PING_CHANNEL, channelIsListening);
    }

    public boolean isHandshaken(UUID playerId) {
        return state.isHandshaken(playerId);
    }

    public void onQuit(UUID playerId) {
        state.onQuit(playerId);
    }

    public void clear() {
        state.clear();
    }
}
