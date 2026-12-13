package com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class LegacyHandshakeRegistryTest {
    @Test
    void sendsTheLegacyPingOnlyAfterTheClientRegistersThatChannelAndOnlyOnce() {
        LegacyHandshakeRegistry state = new LegacyHandshakeRegistry();
        UUID player = UUID.fromString("f5b201c5-6fe2-431c-bbc0-d1fb8ca79a53");

        assertFalse(state.onChannelRegistered(player, "jade:request_block", true));
        assertFalse(state.onChannelRegistered(player, LegacyHandshakeRegistry.SERVER_PING_CHANNEL, false));
        assertFalse(state.isHandshaken(player));
        assertTrue(state.onChannelRegistered(player, LegacyHandshakeRegistry.SERVER_PING_CHANNEL, true));
        assertTrue(state.isHandshaken(player));
        assertFalse(state.onChannelRegistered(player, LegacyHandshakeRegistry.SERVER_PING_CHANNEL, true));

        state.onQuit(player);
        assertFalse(state.isHandshaken(player));
    }
}
