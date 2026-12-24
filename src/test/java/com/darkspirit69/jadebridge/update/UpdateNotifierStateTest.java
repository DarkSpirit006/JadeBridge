package com.darkspirit69.jadebridge.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * C9 update-state wording: every failure path reports the fail-soft
 * {@code update check: unavailable (reason)} line, and success states name the
 * release. Pure-function coverage of {@code stateForResult} plus the
 * unbound-gate fallback; the live Modrinth query itself stays a CI notice
 * (fixture tests cover the parsing pipeline).
 */
class UpdateNotifierStateTest {

    @Test
    void checkFailedIsUnavailableWithReason() {
        String line = UpdateNotifier.stateForResult(UpdateResult.checkFailed("26.4"));
        assertTrue(line.startsWith("unavailable ("), line);
        assertTrue(line.contains("Modrinth"), line);
    }

    @Test
    void unsupportedMinecraftIsUnavailableWithReason() {
        String line = UpdateNotifier.stateForResult(UpdateResult.unsupportedMinecraft(null));
        assertTrue(line.startsWith("unavailable ("), line);
        assertTrue(line.contains("supported range"), line);
    }

    @Test
    void noCompatibleReleaseIsHonestNotUnavailable() {
        String line = UpdateNotifier.stateForResult(UpdateResult.noCompatibleRelease("26.4"));
        assertTrue(line.contains("no release published yet"), line);
    }

    @Test
    void releaseFoundNamesTheVersion() {
        String line = UpdateNotifier.stateForResult(UpdateResult.releaseFound(
                "26.4", "2.1.0", List.of("2.1.0"), "version-id",
                "JadeBridge-2.1.0-mc26.4.jar", "https://example.invalid/jar", "https://example.invalid/page"));
        assertTrue(line.contains("v2.1.0"), line);
        assertTrue(line.contains("26.4"), line);
    }

    @Test
    void unboundGateReportsUnavailableInsteadOfThrowing() {
        UniversalUpdateGate gate = new UniversalUpdateGate();
        assertEquals("unavailable (update service not bound)", gate.stateLine());
    }
}
