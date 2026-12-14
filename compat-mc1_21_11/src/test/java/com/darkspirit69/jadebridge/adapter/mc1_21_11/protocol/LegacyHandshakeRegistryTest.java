package com.darkspirit69.jadebridge.adapter.mc1_21_11.protocol;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class LegacyHandshakeRegistryTest {
    private static final UUID PLAYER = UUID.fromString("f5b201c5-6fe2-431c-bbc0-d1fb8ca79a53");
    private static final String CHANNEL = LegacyHandshakeRegistry.SERVER_HANDSHAKE_CHANNEL;

    @Test
    void joinBeforeChannelRegistrationQueuesAndSendsExactlyOnceWhenRegistrationArrives() {
        LegacyHandshakeRegistry state = new LegacyHandshakeRegistry();
        assertFalse(state.onJoin(PLAYER, false));
        assertTrue(state.isPending(PLAYER));
        assertFalse(state.isHandshaken(PLAYER));

        // The registration event, not a potentially stale channel snapshot, releases the pending reply.
        assertTrue(state.onChannelRegistered(PLAYER, CHANNEL));
        assertFalse(state.isPending(PLAYER));
        assertTrue(state.isHandshaken(PLAYER));
        assertFalse(state.onChannelRegistered(PLAYER, CHANNEL));
    }

    @Test
    void channelRegisteredBeforeJoinDoesNotLoseOrDuplicateTheHandshake() {
        LegacyHandshakeRegistry state = new LegacyHandshakeRegistry();
        // A registration event before the join handler is ignored; join's current channel
        // snapshot supplies the same proof and sends the one reply.
        assertFalse(state.onChannelRegistered(PLAYER, CHANNEL));
        assertTrue(state.onJoin(PLAYER, true));
        assertFalse(state.isPending(PLAYER));
        assertFalse(state.onChannelRegistered(PLAYER, CHANNEL));
        assertTrue(state.isHandshaken(PLAYER));
    }

    @Test
    void disconnectClearsPendingResponseAndReconnectCanRegisterAgain() {
        LegacyHandshakeRegistry state = new LegacyHandshakeRegistry();
        assertFalse(state.onJoin(PLAYER, false));
        assertTrue(state.isPending(PLAYER));

        state.onQuit(PLAYER);
        assertFalse(state.isPending(PLAYER));
        assertFalse(state.isHandshaken(PLAYER));
        assertFalse(state.onChannelRegistered(PLAYER, CHANNEL)); // stale event after disconnect

        assertFalse(state.onJoin(PLAYER, false));
        assertTrue(state.isPending(PLAYER));
        assertTrue(state.onChannelRegistered(PLAYER, CHANNEL));
        assertFalse(state.isPending(PLAYER));
        assertTrue(state.isHandshaken(PLAYER));
    }

    @Test
    void ignoresInvalidRegistrationEventsAndClearDropsBothStates() {
        LegacyHandshakeRegistry state = new LegacyHandshakeRegistry();
        assertFalse(state.onChannelRegistered(null, CHANNEL));
        assertFalse(state.onChannelRegistered(PLAYER, "minecraft:brand"));
        assertFalse(state.onJoin(null, false));
        assertFalse(state.isPending(PLAYER));

        state.onJoin(PLAYER, false);
        assertTrue(state.isPending(PLAYER));
        state.clear();
        assertFalse(state.isPending(PLAYER));
        assertFalse(state.isHandshaken(PLAYER));
    }

    @Test
    void requestsRequireHandshakeAndListeningReceiveChannelAndAreClearedOnQuit() {
        LegacyHandshakeRegistry state = new LegacyHandshakeRegistry();
        LegacyRequestPolicy requests = new LegacyRequestPolicy();
        assertFalse(requests.admitEntity(PLAYER, 4, state.isHandshaken(PLAYER), true, 1_000));

        assertFalse(state.onJoin(PLAYER, false));
        assertTrue(state.onChannelRegistered(PLAYER, CHANNEL));
        assertFalse(requests.admitEntity(PLAYER, 4, state.isHandshaken(PLAYER), false, 1_001));
        assertTrue(requests.admitEntity(PLAYER, 4, state.isHandshaken(PLAYER), true, 1_002));

        state.onQuit(PLAYER);
        requests.onQuit(PLAYER);
        assertFalse(state.isPending(PLAYER));
        assertFalse(requests.admitEntity(PLAYER, 4, state.isHandshaken(PLAYER), true, 1_003));
    }
}
