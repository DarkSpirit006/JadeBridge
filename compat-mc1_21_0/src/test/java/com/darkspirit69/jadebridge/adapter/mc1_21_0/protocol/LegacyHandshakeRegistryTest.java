package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class LegacyHandshakeRegistryTest {
    @Test
    void entityRequestsRequireThePingSessionAndAreClearedOnQuit() {
        LegacyHandshakeRegistry sessions = new LegacyHandshakeRegistry();
        LegacyRequestPolicy requests = new LegacyRequestPolicy();
        UUID player = UUID.fromString("f5b201c5-6fe2-431c-bbc0-d1fb8ca79a53");

        assertFalse(requests.admitEntity(player, 4, sessions.isHandshaken(player), true, 1_000));
        assertTrue(sessions.onChannelRegistered(
                player, LegacyHandshakeRegistry.SERVER_PING_CHANNEL, true));
        assertTrue(requests.admitEntity(player, 4, sessions.isHandshaken(player), true, 1_001));
        sessions.onQuit(player);
        requests.onQuit(player);
        assertFalse(requests.admitEntity(player, 4, sessions.isHandshaken(player), true, 1_002));
    }

    @Test
    void sendsOneHandshakeOnlyAfterTheClientRegistersTheServerPingChannel() {
        LegacyHandshakeRegistry state = new LegacyHandshakeRegistry();
        UUID player = UUID.fromString("f5b201c5-6fe2-431c-bbc0-d1fb8ca79a53");

        assertFalse(state.onChannelRegistered(null, LegacyHandshakeRegistry.SERVER_PING_CHANNEL, true));
        assertFalse(state.onChannelRegistered(player, LegacyHandshakeRegistry.SERVER_PING_CHANNEL, false));
        assertFalse(state.onChannelRegistered(player, "minecraft:brand", true));
        assertFalse(state.isHandshaken(player));

        assertTrue(state.onChannelRegistered(player, LegacyHandshakeRegistry.SERVER_PING_CHANNEL, true));
        assertTrue(state.isHandshaken(player));
        assertFalse(state.onChannelRegistered(player, LegacyHandshakeRegistry.SERVER_PING_CHANNEL, true));

        state.onQuit(player);
        assertFalse(state.isHandshaken(player));
        assertTrue(state.onChannelRegistered(player, LegacyHandshakeRegistry.SERVER_PING_CHANNEL, true));
    }
}
