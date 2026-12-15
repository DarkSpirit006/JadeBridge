package com.darkspirit69.jadebridge.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class HandshakeDeferralTest {
    @Test
    void repliesAreCopiedPolledOnceAndIsolatedPerPluginInstance() {
        UUID player = UUID.randomUUID();
        HandshakeDeferral first = new HandshakeDeferral();
        HandshakeDeferral second = new HandshakeDeferral();
        byte[] body = {1, 2, 3};
        first.defer(player, body);
        body[0] = 9;

        assertEquals(1, first.pendingCount());
        assertEquals(0, second.pendingCount());
        assertArrayEquals(new byte[] {1, 2, 3}, first.poll(player));
        assertNull(first.poll(player));

        first.defer(player, new byte[] {4});
        first.discard(player);
        assertNull(first.poll(player));
    }
}
