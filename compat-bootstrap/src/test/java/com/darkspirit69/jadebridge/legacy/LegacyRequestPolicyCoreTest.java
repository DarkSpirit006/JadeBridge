package com.darkspirit69.jadebridge.legacy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class LegacyRequestPolicyCoreTest {
    private static final UUID PLAYER = UUID.fromString("e130376b-c50a-416f-a688-79f24cc5b64c");

    @Test
    void blockAndEntityWindowsRemainIndependentAndAreCleanedOnQuit() {
        LegacyRequestPolicyCore policy = new LegacyRequestPolicyCore();
        for (int i = 0; i < LegacyRequestPolicyCore.REQUESTS_PER_SECOND; i++) {
            assertTrue(policy.admitBlock(PLAYER, 1, true, true, 1_000));
        }
        assertFalse(policy.admitBlock(PLAYER, 1, true, true, 1_000));
        assertTrue(policy.admitEntity(PLAYER, 1, true, true, 1_000));

        policy.onQuit(PLAYER);
        assertTrue(policy.admitBlock(PLAYER, 1, true, true, 1_000));
        assertTrue(policy.admitEntity(PLAYER, 1, true, true, 1_000));
    }

    @Test
    void admissionFailsClosedForMalformedOrUngatedRequests() {
        LegacyRequestPolicyCore policy = new LegacyRequestPolicyCore();
        assertFalse(policy.admitBlock(null, 1, true, true, 1_000));
        assertFalse(policy.admitBlock(PLAYER, 0, true, true, 1_000));
        assertFalse(policy.admitBlock(PLAYER, LegacyRequestPolicyCore.MAX_PACKET_BYTES + 1,
                true, true, 1_000));
        assertFalse(policy.admitBlock(PLAYER, 1, false, true, 1_000));
        assertFalse(policy.admitBlock(PLAYER, 1, true, false, 1_000));
    }

    @Test
    void reachAndVisibilityGuardsRejectInvalidOrHiddenTargets() {
        assertTrue(LegacyRequestPolicyCore.canReadBlock(625.0, 4.0, true));
        assertFalse(LegacyRequestPolicyCore.canReadBlock(625.0, 4.0, false));
        assertFalse(LegacyRequestPolicyCore.canReadBlock(Double.NaN, 4.0, true));
        assertTrue(LegacyRequestPolicyCore.canReadEntity(625.0, 4.0, true, false, true));
        assertFalse(LegacyRequestPolicyCore.canReadEntity(0.0, 4.0, true, true, true));
        assertFalse(LegacyRequestPolicyCore.canReadEntity(Double.POSITIVE_INFINITY, 4.0,
                true, false, true));
        assertFalse(LegacyRequestPolicyCore.isTargetVisible(true, false, false,
                false, false, true, true));
        assertFalse(LegacyRequestPolicyCore.isTargetVisible(false, false, false,
                false, true, true, false));
        assertTrue(LegacyRequestPolicyCore.isTargetVisible(false, false, false,
                false, true, true, true));
    }
}
