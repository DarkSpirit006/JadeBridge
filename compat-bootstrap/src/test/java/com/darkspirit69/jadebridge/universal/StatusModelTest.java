package com.darkspirit69.jadebridge.universal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.util.List;
import org.junit.jupiter.api.Test;

class StatusModelTest {

    private static StatusModel model(RuntimePlatform family, String mc) {
        StatusModel.EvidenceSplit split = StatusModel.evidenceSplit(family, mc);
        return new StatusModel(
                "JadeBridge",
                "2.0.0-pre.1",
                "JadeBridge-universal.jar",
                family.name(),
                mc,
                "Paper1216Adapter",
                "legacy-ping-2 (Jade 15.11.x)",
                "not checked yet",
                3,
                List.of("jade:object_name"),
                1,
                List.of("minecraft:mob_growth", "minecraft:potion_effects"),
                2,
                "off",
                3_725_000L,
                split.works(),
                split.doesNotWork());
    }

    @Test
    void headlineCarriesVersionAndMinecraftTuple() {
        String headline = model(RuntimePlatform.PAPER, "1.21.1").headline();
        assertTrue(headline.startsWith("JadeBridge 2.0.0-pre.1"), headline);
        assertTrue(headline.contains("Minecraft 1.21.1"), headline);
        assertTrue(headline.contains("PAPER"), headline);
    }

    @Test
    void consoleLinesIncludeEverySectionAndHonestFallbacks() {
        List<String> lines = model(RuntimePlatform.PAPER, "1.21.1").consoleLines();
        assertTrue(lines.stream().anyMatch(l -> l.startsWith("era: ")));
        assertTrue(lines.stream().anyMatch(l -> l.contains("sessions (Jade handshake): 3")));
        assertTrue(lines.stream().anyMatch(l -> l.contains("providers (block): 1 registered")));
        assertTrue(lines.stream().anyMatch(l -> l.startsWith("update: ")));
        assertTrue(lines.stream().anyMatch(l -> l.startsWith("debug: off")));
        assertTrue(lines.stream().anyMatch(l -> l.startsWith("uptime: 1h 2m")));
        assertTrue(lines.stream().anyMatch(l -> l.contains("works (evidence-backed)")));
        assertTrue(lines.stream().anyMatch(l -> l.contains("doesn't work / not verified")));
        assertTrue(lines.stream().anyMatch(l ->
                l.contains("docs/JADE_CLIENT_VALIDATION.md, Evidence boundary")));
    }

    @Test
    void notTrackedEraFieldsSaySoInsteadOfInventingCounts() {
        StatusModel.EvidenceSplit split =
                StatusModel.evidenceSplit(RuntimePlatform.PAPER, "26.4");
        StatusModel honest = new StatusModel(
                "JadeBridge", "2.0.0-pre.1", null, "PAPER", "26.4", "Paper264Adapter",
                "Paper 26.4 Jade adapter", "unavailable (not bound)", -1, null, -1, null, -1,
                null, 1_000L, split.works(), split.doesNotWork());
        List<String> lines = honest.consoleLines();
        assertTrue(lines.stream().anyMatch(l ->
                l.equals("sessions (Jade handshake): not tracked on this era")));
        assertTrue(lines.stream().anyMatch(l ->
                l.equals("providers (block): not tracked on this era")));
        assertTrue(lines.stream().anyMatch(l -> l.equals("debug: not tracked on this era")));
    }

    @Test
    void evidenceSplitCitesRegistryReferencesForKnownRowsAndFailsClosedForUnknownOnes() {
        StatusModel.EvidenceSplit known =
                StatusModel.evidenceSplit(RuntimePlatform.PAPER, "1.21.1");
        assertFalse(known.works().isEmpty() && known.doesNotWork().isEmpty());
        for (String line : known.works()) {
            assertTrue(line.contains(":"), line);
        }
        StatusModel.EvidenceSplit unknown =
                StatusModel.evidenceSplit(RuntimePlatform.PURPUR, "99.9");
        assertTrue(unknown.doesNotWork().stream()
                .anyMatch(l -> l.contains("no registry row")), unknown.doesNotWork().toString());
        assertTrue(unknown.doesNotWork().stream()
                .anyMatch(l -> l.contains("Evidence boundary")));
    }

    @Test
    void uptimeFormatsAcrossMagnitudes() {
        assertEquals("45s", StatusModel.formatUptime(45_000L));
        assertEquals("4m 5s", StatusModel.formatUptime(245_000L));
        assertEquals("1h 2m", StatusModel.formatUptime(3_725_000L));
        assertEquals("0s", StatusModel.formatUptime(-5L));
    }

    @Test
    void providerLineJoinsCountsAndAdvertisedIds() {
        String line = StatusModel.providerLine("entity", 4,
                List.of("minecraft:mob_growth", "minecraft:potion_effects"));
        assertTrue(line.contains("4 registered"), line);
        assertTrue(line.contains("2 advertised"), line);
        assertTrue(line.contains("minecraft:mob_growth"), line);
        assertNotNull(StatusModel.providerLine("block", -1, null));
    }
}
