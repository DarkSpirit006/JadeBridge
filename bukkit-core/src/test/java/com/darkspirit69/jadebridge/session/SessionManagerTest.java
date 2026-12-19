package com.darkspirit69.jadebridge.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class SessionManagerTest {
    private record Limits(int blockRequestLimit, int entityRequestLimit) implements SessionSettings {
    }

    @Test
    void sessionsAreInstanceScopedAndSnapshotConfigurableLimitsAtEstablishment() {
        UUID player = UUID.randomUUID();
        SessionManager first = new SessionManager();
        SessionManager second = new SessionManager();
        JadeSession session = first.establish(player, "9", new Limits(1, 2));

        assertTrue(first.isJadeClient(player));
        assertFalse(second.isJadeClient(player));
        assertTrue(session.tryAcquireBlockRequest(1_000L));
        assertFalse(session.tryAcquireBlockRequest(1_001L));
        assertTrue(session.tryAcquireEntityRequest(1_000L));
        assertTrue(session.tryAcquireEntityRequest(1_001L));
        assertFalse(session.tryAcquireEntityRequest(1_002L));
        assertTrue(session.tryAcquireBlockRequest(2_000L));

        JadeSession replaced = first.establish(player, "9", new Limits(3, 3));
        assertNotSame(session, replaced);
        assertEquals(1, first.activeSessions());
        first.remove(player);
        assertNull(first.get(player));
    }
}
