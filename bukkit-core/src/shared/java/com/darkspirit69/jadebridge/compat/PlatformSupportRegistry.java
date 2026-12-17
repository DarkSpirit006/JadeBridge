package com.darkspirit69.jadebridge.compat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Default-denied runtime qualification registry. Entries are exact artifact-kind,
 * server-family, and version tuples; Java is a minimum feature floor and evidence
 * categories remain individually recorded.
 */
public final class PlatformSupportRegistry {
    private static final String CI_RUN = "GitHub Actions Build 49319538037";
    private static final String EXPERIMENTAL_ARTIFACT_SHA256 =
            "12120beaf4a45029c3259d10b1208fe46f885bfe6e15c1ba9e96de935407a626";
    private static final PlatformSupportRegistry CURRENT = createCurrent();

    private final Map<SupportTuple, RegistryEntry> entries;

    PlatformSupportRegistry(List<RegistryEntry> entries) {
        Map<SupportTuple, RegistryEntry> byTuple = new LinkedHashMap<>();
        for (RegistryEntry entry : entries) {
            RegistryEntry previous = byTuple.putIfAbsent(entry.tuple(), entry);
            if (previous != null) {
                throw new IllegalArgumentException("Duplicate platform support tuple: " + entry.tuple());
            }
        }
        this.entries = Map.copyOf(byTuple);
    }

    public static PlatformSupportRegistry current() {
        return CURRENT;
    }

    /** Existing Paper-lane query; retained as an explicit PAPER_FAMILY lookup. */
    public boolean allows(RuntimePlatform family, String minecraftVersion, int javaFeature) {
        return allows(ArtifactKind.PAPER_FAMILY, family, minecraftVersion, javaFeature);
    }

    /**
     * Exact artifact kind, version, and family match, with the tuple's Java floor
     * treated as a minimum. All other combinations, including absent metadata, are denied.
     */
    public boolean allows(
            ArtifactKind artifactKind, RuntimePlatform family, String minecraftVersion, int javaFeature) {
        if (artifactKind == null || family == null || minecraftVersion == null || javaFeature < 1) {
            return false;
        }
        for (RegistryEntry entry : entries.values()) {
            SupportTuple tuple = entry.tuple();
            if (tuple.artifactKind() == artifactKind
                    && tuple.family() == family
                    && tuple.minecraftVersion().equals(minecraftVersion)
                    && javaFeature >= tuple.javaFloor()
                    && entry.evidence().runtimeGatePassed(tuple)) {
                return true;
            }
        }
        return false;
    }

    /** Immutable checked-in evidence records, exposed for verification and diagnostics. */
    public List<RegistryEntry> entries() {
        return List.copyOf(entries.values());
    }

    private static PlatformSupportRegistry createCurrent() {
        List<RegistryEntry> entries = new ArrayList<>();
        addPaper(entries, "1.21", 21);
        addPaper(entries, "1.21.1", 21);
        addPaper(entries, "1.21.3", 21);
        addPaper(entries, "1.21.4", 21);
        addPaper(entries, "1.21.5", 21);
        addPaper(entries, "1.21.6", 21);
        addPaper(entries, "1.21.7", 21);
        addPaper(entries, "1.21.8", 21);
        addPaper(entries, "1.21.9", 21);
        addPaper(entries, "1.21.10", 21);
        addPaper(entries, "1.21.11", 21);
        addPaper(entries, "26.1.2", 25);
        addPaper(entries, "26.2", 25);
        addPaper(entries, "26.3", 25);
        addPaper(entries, "26.4", 25);
        addBukkit(entries, RuntimePlatform.SPIGOT, "26.4", 21);
        addBukkit(entries, RuntimePlatform.CRAFTBUKKIT, "26.4", 21);
        return new PlatformSupportRegistry(entries);
    }

    private static void addPaper(List<RegistryEntry> entries, String version, int javaFloor) {
        String target = "Paper Minecraft " + version + " / Java " + javaFloor + "+";
        EvidenceItem build = EvidenceItem.passed(CI_RUN + ": target build and unit tests; " + target);
        EvidenceItem artifact = EvidenceItem.passed(CI_RUN + ": artifact/packaging checks; experimental SHA-256 "
                + EXPERIMENTAL_ARTIFACT_SHA256);
        EvidenceItem startup = EvidenceItem.passed(CI_RUN + ": exact-target Paper adapter startup/selection smoke; " + target);
        EvidenceItem shutdown = EvidenceItem.passed(CI_RUN + ": clean adapter/server shutdown smoke; " + target);
        EvidenceItem handshake = EvidenceItem.notTested("No matching Jade-client handshake capture is checked in.");
        EvidenceItem requests = EvidenceItem.notTested("No matching Jade-client block/entity request capture is checked in.");
        EvidenceItem visibleBehavior = EvidenceItem.notTested("No Jade-client tooltip/provider-value observation is checked in.");
        EvidenceItem threading = EvidenceItem.notTested("No dedicated concurrent request or region-ownership stress evidence is checked in.");
        EvidenceRecord evidence = new EvidenceRecord(
                build, artifact, startup, shutdown, handshake, requests, visibleBehavior, threading);
        entries.add(new RegistryEntry(
                new SupportTuple(ArtifactKind.PAPER_FAMILY, RuntimePlatform.PAPER, version, javaFloor), evidence));
    }

    /**
     * Owner-approved lifecycle-level Bukkit-family tuples (B3 pass-2a): build, artifact,
     * startup, and shutdown evidence pass from the exact-target real-server cells; the four
     * client-facing categories remain NOT_TESTED with explicit reasons.
     */
    private static void addBukkit(
            List<RegistryEntry> entries, RuntimePlatform family, String version, int javaFloor) {
        String target = "Bukkit-family " + family + " Minecraft " + version + " / Java " + javaFloor + "+";
        EvidenceItem build = EvidenceItem.passed(
                "GitHub Actions Build 50039337894 (B3 pass-1) and the PR #7 B3 pass-2a run: "
                        + "skeleton build, unit tests, and JVM probes; " + target);
        EvidenceItem artifact = EvidenceItem.passed(
                "PR #7 B3: reproducible JadeBridge-experimental-bukkit-b1-skeleton rebuild "
                        + "(bukkit-hash step) with the SHA-256 recorded in the run artifacts; " + target);
        EvidenceItem startup = EvidenceItem.passed(
                "PR #7 B3 pass-2a real-server cells spigot-26.4 and craftbukkit-26.4: pinned "
                        + "bootstrap JAR boot (SHA-256 pre-boot), plugin load, and adapter activation "
                        + "smoke; " + target);
        EvidenceItem shutdown = EvidenceItem.passed(
                "PR #7 B3 pass-2a real-server cells: clean adapter/server shutdown smoke "
                        + "(exit 0 and Stopping server); " + target);
        EvidenceItem handshake = EvidenceItem.notTested("No matching Jade-client handshake capture is checked in.");
        EvidenceItem requests = EvidenceItem.notTested("No matching Jade-client block/entity request capture is checked in.");
        EvidenceItem visibleBehavior = EvidenceItem.notTested("No Jade-client tooltip/provider-value observation is checked in.");
        EvidenceItem threading = EvidenceItem.notTested("No dedicated concurrent request or region-ownership stress evidence is checked in.");
        EvidenceRecord evidence = new EvidenceRecord(
                build, artifact, startup, shutdown, handshake, requests, visibleBehavior, threading);
        entries.add(new RegistryEntry(
                new SupportTuple(ArtifactKind.BUKKIT_FAMILY, family, version, javaFloor), evidence));
    }

    public record SupportTuple(
            ArtifactKind artifactKind, RuntimePlatform family, String minecraftVersion, int javaFloor) {
        public SupportTuple {
            Objects.requireNonNull(artifactKind, "artifactKind");
            Objects.requireNonNull(family, "family");
            if (family == RuntimePlatform.UNKNOWN) {
                throw new IllegalArgumentException("UNKNOWN cannot be a qualified server family");
            }
            boolean bukkitFamily = family == RuntimePlatform.SPIGOT || family == RuntimePlatform.CRAFTBUKKIT;
            if ((artifactKind == ArtifactKind.BUKKIT_FAMILY) != bukkitFamily) {
                throw new IllegalArgumentException("Artifact kind and server family belong to different lanes");
            }
            if (minecraftVersion == null || minecraftVersion.isBlank()) {
                throw new IllegalArgumentException("Minecraft version must be exact and non-blank");
            }
            if (javaFloor < 1 || (artifactKind == ArtifactKind.BUKKIT_FAMILY && javaFloor < 21)) {
                throw new IllegalArgumentException("Java floor is below the artifact minimum");
            }
        }
    }

    /** Every roadmap evidence field is mandatory; no partial builder/default status exists. */
    public record EvidenceRecord(
            EvidenceItem build,
            EvidenceItem artifact,
            EvidenceItem startup,
            EvidenceItem shutdown,
            EvidenceItem handshake,
            EvidenceItem requests,
            EvidenceItem visibleBehavior,
            EvidenceItem threading) {
        public EvidenceRecord {
            Objects.requireNonNull(build, "build");
            Objects.requireNonNull(artifact, "artifact");
            Objects.requireNonNull(startup, "startup");
            Objects.requireNonNull(shutdown, "shutdown");
            Objects.requireNonNull(handshake, "handshake");
            Objects.requireNonNull(requests, "requests");
            Objects.requireNonNull(visibleBehavior, "visibleBehavior");
            Objects.requireNonNull(threading, "threading");
        }

        private boolean lifecycleGatePassed() {
            return build.status() == EvidenceStatus.PASS
                    && artifact.status() == EvidenceStatus.PASS
                    && startup.status() == EvidenceStatus.PASS
                    && shutdown.status() == EvidenceStatus.PASS;
        }

        private boolean handshakeAndRequestsPassed() {
            return handshake.status() == EvidenceStatus.PASS
                    && requests.status() == EvidenceStatus.PASS;
        }

        private boolean threadingPassed() {
            return threading.status() == EvidenceStatus.PASS;
        }

        private boolean runtimeGatePassed(SupportTuple tuple) {
            if (!lifecycleGatePassed()) {
                return false;
            }
            if (tuple.artifactKind() == ArtifactKind.BUKKIT_FAMILY) {
                // Owner-approved lifecycle-level qualification (B3 pass-2a): handshake,
                // request, visible-behavior, and threading evidence stay NOT_TESTED and
                // are never inferred from lifecycle smoke.
                return true;
            }
            if (tuple.family() != RuntimePlatform.PAPER && !handshakeAndRequestsPassed()) {
                return false;
            }
            return tuple.family() != RuntimePlatform.FOLIA || threadingPassed();
        }
    }

    /** A registry entry cannot be created unless all required evidence is present and runtime gates pass. */
    public record RegistryEntry(SupportTuple tuple, EvidenceRecord evidence) {
        public RegistryEntry {
            Objects.requireNonNull(tuple, "tuple");
            Objects.requireNonNull(evidence, "evidence");
            if (tuple.artifactKind() == ArtifactKind.BUKKIT_FAMILY) {
                // Owner-approved lifecycle-level gate (B3 pass-2a): the four lifecycle
                // categories must pass; the client-facing categories stay independently
                // recorded as NOT_TESTED and are never inferred.
                if (!evidence.lifecycleGatePassed()) {
                    throw new IllegalArgumentException(
                            "Bukkit-family tuples require build, artifact, startup, and shutdown evidence to pass");
                }
            } else {
                if (!evidence.lifecycleGatePassed()) {
                    throw new IllegalArgumentException("Build, artifact, startup, and shutdown evidence must pass");
                }
                if (tuple.family() != RuntimePlatform.PAPER && !evidence.handshakeAndRequestsPassed()) {
                    throw new IllegalArgumentException(
                            "Non-Paper tuples require handshake and requests evidence to pass");
                }
                if (tuple.family() == RuntimePlatform.FOLIA && !evidence.threadingPassed()) {
                    throw new IllegalArgumentException("Folia tuples additionally require threading evidence to pass");
                }
            }
        }
    }

    public record EvidenceItem(EvidenceStatus status, String reference) {
        public EvidenceItem {
            Objects.requireNonNull(status, "status");
            if (reference == null || reference.isBlank()) {
                throw new IllegalArgumentException("Every evidence field needs a recorded reference or reason");
            }
        }

        public static EvidenceItem passed(String reference) {
            return new EvidenceItem(EvidenceStatus.PASS, reference);
        }

        public static EvidenceItem notTested(String reason) {
            return new EvidenceItem(EvidenceStatus.NOT_TESTED, reason);
        }
    }

    public enum EvidenceStatus {
        PASS,
        NOT_TESTED
    }
}
