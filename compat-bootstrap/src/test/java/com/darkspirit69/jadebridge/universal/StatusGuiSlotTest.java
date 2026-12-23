package com.darkspirit69.jadebridge.universal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Slot-model contract for the status GUI (C10 Part 3): the update slot and the
 * close slot are fixed, distinct, and inside the 27-slot chest. The fill()
 * wiring itself renders on the per-era Bukkit surface and is covered by the
 * manual test steps in the C10 report.
 */
class StatusGuiSlotTest {

    @Test
    void updateSlotIsClockTwelve() {
        assertEquals(12, StatusGui.UPDATE_SLOT);
    }

    @Test
    void closeSlotIsBarrierTwentySix() {
        assertEquals(26, StatusGui.CLOSE_SLOT);
    }

    @Test
    void slotsAreDistinctAndInsideTheChest() {
        assertNotEquals(StatusGui.UPDATE_SLOT, StatusGui.CLOSE_SLOT);
        assertTrue(StatusGui.UPDATE_SLOT >= 0 && StatusGui.UPDATE_SLOT < 27);
        assertTrue(StatusGui.CLOSE_SLOT >= 0 && StatusGui.CLOSE_SLOT < 27);
    }

    @Test
    void statusModelHeadlineStaysStableForTheSmokeGate() {
        StatusModel model = new StatusModel(
                "JadeBridge", "2.0.0-pre.1", "JadeBridge.jar",
                "PAPER", "1.21.6", "Paper1216Adapter", "Paper 1.21.6 Jade 19.0.1",
                "not checked yet", 0, java.util.List.of("jade:object_name"), 1,
                java.util.List.of("minecraft:mob_growth"), 1,
                "off", 60_000L, java.util.List.of("build: test"), java.util.List.of());
        assertEquals("JadeBridge 2.0.0-pre.1 — Minecraft 1.21.6 / PAPER (adapter Paper1216Adapter)",
                model.headline());
    }
}
