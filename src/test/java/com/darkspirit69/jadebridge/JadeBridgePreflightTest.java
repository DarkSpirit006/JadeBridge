package com.darkspirit69.jadebridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class JadeBridgePreflightTest {
    @Test
    void paperEntryRejectsBukkitFamilyArtifactBeforeNmsHandoff() {
        assertTrue(JadeBridge.paperArtifactConflict("JadeBridgeBukkit"::equals)
                .contains("JadeBridgeBukkit"));
        assertNull(JadeBridge.paperArtifactConflict("JadeBridge"::equals));
    }
    @Test
    void expected264Running263RejectsWithWrongJarReason() {
        assertTrue(PlatformSupportRegistry.current().allows(RuntimePlatform.PAPER, "26.3", 25));

        assertEquals(JadeBridge.PreflightDecision.WRONG_JAR, JadeBridge.preflightDecision(
                RuntimePlatform.PAPER, "26.3", 25, Set.of("26.4")));
        assertFalse(JadeBridge.preflightAllows(RuntimePlatform.PAPER, "26.3", 25, Set.of("26.4")));
    }

    @Test
    void expected264RunningQualified1215RejectsWithWrongJarReason() {
        // Java 21 makes the running 1.21.5 tuple qualified even though the fixed artifact targets 26.4.
        assertTrue(PlatformSupportRegistry.current().allows(RuntimePlatform.PAPER, "1.21.5", 21));

        assertEquals(JadeBridge.PreflightDecision.WRONG_JAR, JadeBridge.preflightDecision(
                RuntimePlatform.PAPER, "1.21.5", 21, Set.of("26.4")));
        assertFalse(JadeBridge.preflightAllows(RuntimePlatform.PAPER, "1.21.5", 21, Set.of("26.4")));
    }

    @Test
    void expected264Running264Java24RejectsWithNoEvidenceReason() {
        assertEquals(JadeBridge.PreflightDecision.NO_EVIDENCE, JadeBridge.preflightDecision(
                RuntimePlatform.PAPER, "26.4", 24, Set.of("26.4")));
        assertFalse(JadeBridge.preflightAllows(RuntimePlatform.PAPER, "26.4", 24, Set.of("26.4")));
    }

    @Test
    void matchingQualifiedPaperTupleAccepts() {
        assertEquals(JadeBridge.PreflightDecision.ALLOWED, JadeBridge.preflightDecision(
                RuntimePlatform.PAPER, "26.4", 25, Set.of("26.4")));
        assertTrue(JadeBridge.preflightAllows(RuntimePlatform.PAPER, "26.4", 25, Set.of("26.4")));
    }

    @Test
    void expectedVersionsHandle264And2641AsExplicitStrings() {
        Set<String> target264 = Set.of("26.4", "26.4.1");

        assertEquals(JadeBridge.PreflightDecision.ALLOWED, JadeBridge.preflightDecision(
                RuntimePlatform.PAPER, "26.4", 25, target264));
        assertEquals(JadeBridge.PreflightDecision.ALLOWED, JadeBridge.preflightDecision(
                RuntimePlatform.PAPER, "26.4.1", 25, target264));
        // Exact strings only: 26.4.0 and 26.4.2 are not accepted versions.
        assertEquals(JadeBridge.PreflightDecision.WRONG_JAR, JadeBridge.preflightDecision(
                RuntimePlatform.PAPER, "26.4.0", 25, target264));
        assertEquals(JadeBridge.PreflightDecision.WRONG_JAR, JadeBridge.preflightDecision(
                RuntimePlatform.PAPER, "26.4.2", 25, target264));
        // 26.4.1 stays evidence-gated below its Java 25 floor.
        assertEquals(JadeBridge.PreflightDecision.NO_EVIDENCE, JadeBridge.preflightDecision(
                RuntimePlatform.PAPER, "26.4.1", 24, target264));
    }

    @Test
    void nonPaperFamilyRejectsBeforeVersionComparison() {
        assertEquals(JadeBridge.PreflightDecision.UNSUPPORTED_PLATFORM, JadeBridge.preflightDecision(
                RuntimePlatform.FOLIA, "26.3", 25, Set.of("26.4")));
        assertEquals(JadeBridge.PreflightDecision.UNSUPPORTED_PLATFORM, JadeBridge.preflightDecision(
                RuntimePlatform.PURPUR, "26.4", 25, Set.of("26.4")));
    }

    @Test
    void wrongJarRejectsBeforeRegistryAndJavaFloorChecks() {
        assertEquals(JadeBridge.PreflightDecision.WRONG_JAR, JadeBridge.preflightDecision(
                RuntimePlatform.PAPER, "1.21.0", 17, Set.of("26.4")));
        assertEquals(JadeBridge.PreflightDecision.NO_EVIDENCE, JadeBridge.preflightDecision(
                RuntimePlatform.PAPER, "1.21.0", 21, Set.of("1.21.0")));
    }

    @Test
    void mismatchedFixedTargetCannotReachNmsInitialization() {
        AtomicInteger initializations = new AtomicInteger();
        Runnable initializationProbe = initializations::incrementAndGet;

        for (String runningVersion : List.of("26.3", "1.21.5")) {
            int javaFeature = runningVersion.startsWith("26.") ? 25 : 21;
            assertThrows(IllegalStateException.class, () -> JadeBridge.initializeFixedTargetNms(
                    RuntimePlatform.PAPER, runningVersion, javaFeature, Set.of("26.4"),
                    initializationProbe));
        }

        assertEquals(0, initializations.get());
    }

    @Test
    void fixedTargetNmsHandoffRunsOnlyForAllowedExactTuple() {
        AtomicBoolean initialized = new AtomicBoolean();

        JadeBridge.initializeFixedTargetNms(
                RuntimePlatform.PAPER, "26.4", 25, Set.of("26.4"), () -> initialized.set(true));

        assertTrue(initialized.get());
        assertThrows(IllegalStateException.class, () -> JadeBridge.initializeFixedTargetNms(
                RuntimePlatform.PAPER, "26.4", 24, Set.of("26.4"), () -> initialized.set(false)));
        assertTrue(initialized.get());
    }
}
