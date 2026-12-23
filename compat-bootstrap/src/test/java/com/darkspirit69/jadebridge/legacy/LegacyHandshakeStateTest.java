package com.darkspirit69.jadebridge.legacy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class LegacyHandshakeStateTest {
    private static final UUID PLAYER = UUID.fromString("3469bf51-b437-4fa5-b131-c81c20707126");
    private static final String PING = "jade:server_ping_v1";
    private static final String HANDSHAKE = "jade:server_handshake";

    @Test
    void registeredChannelHandshakeIsExactOneShotAndSessionScoped() {
        RegisteredChannelHandshakeState state = new RegisteredChannelHandshakeState();
        assertFalse(state.onChannelRegistered(PLAYER, "other:channel", PING, true));
        assertFalse(state.onChannelRegistered(PLAYER, PING, PING, false));
        assertTrue(state.onChannelRegistered(PLAYER, PING, PING, true));
        assertFalse(state.onChannelRegistered(PLAYER, PING, PING, true));
        assertTrue(state.isHandshaken(PLAYER));
        state.onQuit(PLAYER);
        assertFalse(state.isHandshaken(PLAYER));
    }

    @Test
    void joinHandshakePreservesRegistrationOrderAndPendingState() {
        JoinChannelHandshakeState state = new JoinChannelHandshakeState();
        assertFalse(state.onJoin(PLAYER, false));
        assertTrue(state.isPending(PLAYER));
        assertFalse(state.onChannelRegistered(PLAYER, "wrong:channel", HANDSHAKE));
        assertTrue(state.onChannelRegistered(PLAYER, HANDSHAKE, HANDSHAKE));
        assertTrue(state.isHandshaken(PLAYER));
        assertFalse(state.isPending(PLAYER));
        assertFalse(state.onJoin(PLAYER, true));
        state.onQuit(PLAYER);
        assertFalse(state.isHandshaken(PLAYER));
        assertTrue(state.onJoin(PLAYER, true));
    }

    @Test
    void channelRegisteredBeforeJoinDoesNotAuthorizeReply() {
        JoinChannelHandshakeState state = new JoinChannelHandshakeState();
        assertFalse(state.onChannelRegistered(PLAYER, HANDSHAKE, HANDSHAKE));
        assertFalse(state.isHandshaken(PLAYER));
        assertTrue(state.onJoin(PLAYER, true));
    }

    /** C10 Part 2 F3: a failed send releases the one-shot claim so the next event retries. */
    @Test
    void unmarkReleasesOneShotClaimForRetry() {
        RegisteredChannelHandshakeState ping = new RegisteredChannelHandshakeState();
        assertTrue(ping.onChannelRegistered(PLAYER, PING, PING, true));
        ping.unmarkHandshaken(PLAYER);
        assertFalse(ping.isHandshaken(PLAYER));
        assertTrue(ping.onChannelRegistered(PLAYER, PING, PING, true));

        JoinChannelHandshakeState join = new JoinChannelHandshakeState();
        assertTrue(join.onJoin(PLAYER, true));
        join.unmarkHandshaken(PLAYER);
        assertFalse(join.isHandshaken(PLAYER));
        assertTrue(join.onJoin(PLAYER, true));
        join.unmarkHandshaken(PLAYER);
        assertTrue(join.onChannelRegistered(PLAYER, HANDSHAKE, HANDSHAKE));
    }
}
