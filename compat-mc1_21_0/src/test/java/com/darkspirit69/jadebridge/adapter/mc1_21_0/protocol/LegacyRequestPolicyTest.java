package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class LegacyRequestPolicyTest {
    private static final UUID PLAYER = UUID.fromString("cb41c712-5bdd-427c-8c86-5a7e72a4599d");

    @Test
    void rejectsUnauthenticatedUnregisteredEmptyAndOversizedRequests() {
        LegacyRequestPolicy policy = new LegacyRequestPolicy();
        assertFalse(policy.admit(PLAYER, 1, false, true, 1_000));
        assertFalse(policy.admit(PLAYER, 1, true, false, 1_000));
        assertFalse(policy.admit(PLAYER, 0, true, true, 1_000));
        assertFalse(policy.admit(PLAYER, LegacyRequestPolicy.MAX_PACKET_BYTES + 1, true, true, 1_000));
        assertTrue(policy.admit(PLAYER, 1, true, true, 1_000));
    }

    @Test
    void enforcesTwentyRequestsPerSecondAndResetsTheWindow() {
        LegacyRequestPolicy policy = new LegacyRequestPolicy();
        for (int i = 0; i < LegacyRequestPolicy.REQUESTS_PER_SECOND; i++) {
            assertTrue(policy.admit(PLAYER, 1, true, true, 2_000 + i));
        }
        assertFalse(policy.admit(PLAYER, 1, true, true, 2_050));
        assertTrue(policy.admit(PLAYER, 1, true, true, 3_000));
        policy.onQuit(PLAYER);
        assertTrue(policy.admit(PLAYER, 1, true, true, 3_001));
    }

    @Test
    void entityRateLimitIsIndependentFromBlockRateLimitAndRequiresSessionAndReceiveChannel() {
        LegacyRequestPolicy policy = new LegacyRequestPolicy();
        assertFalse(policy.admitEntity(PLAYER, 1, false, true, 4_000));
        assertFalse(policy.admitEntity(PLAYER, 1, true, false, 4_000));
        for (int i = 0; i < LegacyRequestPolicy.REQUESTS_PER_SECOND; i++) {
            assertTrue(policy.admitEntity(PLAYER, 1, true, true, 4_000 + i));
        }
        assertFalse(policy.admitEntity(PLAYER, 1, true, true, 4_050));
        // Jade's block/entity limits are separate buckets, not one shared 20/s counter.
        assertTrue(policy.admit(PLAYER, 1, true, true, 4_050));
        assertTrue(policy.admitEntity(PLAYER, 1, true, true, 5_000));
        policy.onQuit(PLAYER);
        assertTrue(policy.admitEntity(PLAYER, 1, true, true, 5_001));
    }

    @Test
    void rejectsOutOfReachAndUnloadedTargetsWithoutLoadingThem() {
        assertTrue(LegacyRequestPolicy.canReadBlock(625.0, 4.0, true));
        assertFalse(LegacyRequestPolicy.canReadBlock(676.0, 4.0, true));
        assertFalse(LegacyRequestPolicy.canReadBlock(0.0, 4.0, false));
        assertFalse(LegacyRequestPolicy.canReadBlock(Double.NaN, 4.0, true));
    }

    @Test
    void entityVisibilityRejectsHiddenAndNonTargetableEntities() {
        assertTrue(LegacyRequestPolicy.isTargetVisible(false, false, false, false,
                false, true, false));
        assertTrue(LegacyRequestPolicy.isTargetVisible(false, false, false, false,
                true, true, true));
        assertFalse(LegacyRequestPolicy.isTargetVisible(false, false, false, false,
                true, true, false));
        assertFalse(LegacyRequestPolicy.isTargetVisible(false, false, false, false,
                true, false, true));
        assertFalse(LegacyRequestPolicy.isTargetVisible(true, false, false, false,
                false, true, true));
        assertFalse(LegacyRequestPolicy.isTargetVisible(false, true, false, false,
                false, true, true));
        assertFalse(LegacyRequestPolicy.isTargetVisible(false, false, true, false,
                false, true, true));
        assertFalse(LegacyRequestPolicy.isTargetVisible(false, false, false, true,
                false, true, true));
    }

    @Test
    void entityReachRejectsMissingRemovedSpectatorOrOutOfRangeTargets() {
        assertTrue(LegacyRequestPolicy.canReadEntity(625.0, 4.0, true, false, true));
        assertFalse(LegacyRequestPolicy.canReadEntity(676.0, 4.0, true, false, true));
        assertFalse(LegacyRequestPolicy.canReadEntity(0.0, 4.0, false, false, true));
        assertFalse(LegacyRequestPolicy.canReadEntity(0.0, 4.0, true, true, true));
        assertFalse(LegacyRequestPolicy.canReadEntity(0.0, 4.0, true, false, false));
        assertFalse(LegacyRequestPolicy.canReadEntity(Double.POSITIVE_INFINITY, 4.0, true, false, true));
    }
}
