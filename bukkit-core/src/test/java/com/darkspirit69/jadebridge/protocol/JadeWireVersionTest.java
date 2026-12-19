package com.darkspirit69.jadebridge.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JadeWireVersionTest {

    @Test
    void legacyPingTargetsDoNotClaimAHandshakeNumber() {
        for (String version : new String[]{"1.21", "1.21.1", "1.21.3"}) {
            assertTrue(JadeWireVersion.usesLegacyServerPing(version));
            assertNull(JadeWireVersion.handshakeProtocol(version));
        }
        assertFalse(JadeWireVersion.usesLegacyServerPing("1.21.4"));
    }

    @Test
    void handshakeCutoffsFollowJadeReleaseFamilies() {
        assertEquals("7", JadeWireVersion.handshakeProtocol("1.21.4"));
        assertEquals("7", JadeWireVersion.handshakeProtocol("1.21.5"));
        assertEquals("8", JadeWireVersion.handshakeProtocol("1.21.6"));
        assertEquals("8", JadeWireVersion.handshakeProtocol("1.21.8"));
        assertEquals("9", JadeWireVersion.handshakeProtocol("1.21.9"));
        assertEquals("9", JadeWireVersion.handshakeProtocol("1.21.11"));
        assertEquals("9", JadeWireVersion.handshakeProtocol("26.1.2"));
        assertEquals("9", JadeWireVersion.handshakeProtocol("26.4"));
        assertNull(JadeWireVersion.handshakeProtocol("1.21.2"));
        assertNull(JadeWireVersion.handshakeProtocol("not-a-target"));
    }
}
