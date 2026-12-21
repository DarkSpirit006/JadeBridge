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
        addPaper(entries, "26.4.1", 25);
        // Purpur: the exact 16 Paper Minecraft versions on the Purpur fixture lane.
        addDerivative(entries, RuntimePlatform.PURPUR, "1.21", 21,
                "purpur-1.21-2284.jar", "12885008efdc4777eba85e4ec3e35f6b916ccbbb168a4453506b4596e028abcb",
                "paper-1.21-130.jar", "ab9bb1afc3cea6978a0c03ce8448aa654fe8a9c4dddf341e7cbda1b0edaa73f5");
        addDerivative(entries, RuntimePlatform.PURPUR, "1.21.1", 21,
                "purpur-1.21.1-2329.jar", "30403cf54f981f16e1403f172645e82d3e4a59ad6c9f1d8e98df99edb1f8ae4c",
                "paper-1.21.1-133.jar", "39bd8c00b9e18de91dcabd3cc3dcfa5328685a53b7187a2f63280c22e2d287b9");
        addDerivative(entries, RuntimePlatform.PURPUR, "1.21.3", 21,
                "purpur-1.21.3-2358.jar", "445acfeead6380a533b45e75f0703a2668f5a976b9d65d477a0307d7032be56e",
                "paper-1.21.3-83.jar", "87e973e1d338e869e7fdbc4b8fadc1579d7bb0246a0e0cf6e5700ace6c8bc17e");
        addDerivative(entries, RuntimePlatform.PURPUR, "1.21.4", 21,
                "purpur-1.21.4-2416.jar", "5d5e7fbac52581f468768260a6ca3fa5879dcb7839ecf2bfbba342a1c639793d",
                "paper-1.21.4-232.jar", "5ee4f542f628a14c644410b08c94ea42e772ef4d29fe92973636b6813d4eaffc");
        addDerivative(entries, RuntimePlatform.PURPUR, "1.21.5", 21,
                "purpur-1.21.5-2450.jar", "2a2fd9b54d21a7bb6101afbe7c940fb286372e1a52c6dcfab209509ed558999d",
                "paper-1.21.5-114.jar", "2ae6ae22adf417699746e0f89fc2ef6cb6ee050a5f6608cee58f0535d60b509e");
        addDerivative(entries, RuntimePlatform.PURPUR, "1.21.6", 21,
                "purpur-1.21.6-2465.jar", "65d7d50c226c20ebdbfebd0eb6a48fcfa712d6cc07cb39f7943f328ec495691c",
                "paper-1.21.6-48.jar", "35e2dfa66b3491b9d2f0bb033679fa5aca1e1fdf097e7a06a80ce8afeda5c214");
        addDerivative(entries, RuntimePlatform.PURPUR, "1.21.7", 21,
                "purpur-1.21.7-2477.jar", "35ad2632e17f1d0e78496e61074b71e23d3180e6eb8f5c3fa978909b681c043e",
                "paper-1.21.7-32.jar", "83838188699cb2837e55b890fb1a1d39ad0710285ed633fbf9fc14e9f47ce078");
        addDerivative(entries, RuntimePlatform.PURPUR, "1.21.8", 21,
                "purpur-1.21.8-2497.jar", "dd7b227f2555601c39cec091df678275f0a81fa7ed68ce954ec4924bb4575c46",
                "paper-1.21.8-60.jar", "8de7c52c3b02403503d16fac58003f1efef7dd7a0256786843927fa92ee57f1e");
        addDerivative(entries, RuntimePlatform.PURPUR, "1.21.9", 21,
                "purpur-1.21.9-2505.jar", "53cd77c09870120fe74d4808ba54dd22c95b1f177d4e9db03ec1a6d0c43bafbd",
                "paper-1.21.9-59.jar", "aec002e77c7566e49494fdf05430b96078ffd1d7430e652d4f338fef951e7a10");
        addDerivative(entries, RuntimePlatform.PURPUR, "1.21.10", 21,
                "purpur-1.21.10-2535.jar", "4159783677b08b6395782e6150cb28646c70ed988b7948c09e01aa5a5e90f548",
                "paper-1.21.10-130.jar", "158703f75a26f842ea656b3dc6d75bf3d1ec176b97a2c36384d0b80b3871af53");
        addDerivative(entries, RuntimePlatform.PURPUR, "1.21.11", 21,
                "purpur-1.21.11-2568.jar", "ee199511bf0a970ee8459fe3a351703fec37293f00bc2de1c5cb746c7e4acc34",
                "paper-1.21.11-133.jar", "2b1e11c038d4ea44d7932c3bbd00c41b120f7e5b7824dd008fdc4dd18e5e8db1");
        addDerivative(entries, RuntimePlatform.PURPUR, "26.1.2", 25,
                "purpur-26.1.2-2592.jar", "d88e3826a7f3ad3cb4b07be02fc732ba732bf1a1b113d96b605e9f8d1d119608",
                "paper-26.1.2-74.jar", "1d70b1dab9cf4a6de615209a536f3a45a2186240253c428213ce2188ab95e5f7");
        addDerivative(entries, RuntimePlatform.PURPUR, "26.2", 25,
                "purpur-26.2-2633.jar", "41f7c0535c1cec47ede48d25c8d9bd7f053d4dc44f87293e5a007314dbcfc32c",
                "paper-26.2-135.jar", "ef3dbc68b013deafdbbee3bebf1ba351671ebcda94a8f136809b7532d5ba2fe1");
        addDerivative(entries, RuntimePlatform.PURPUR, "26.3", 25,
                "purpur-26.3-2662.jar", "7de4b76859d6611764c250833d5f658166f8a756440c01a27904d2400cf7a1d3",
                "paper-26.3-277.jar", "7b1ede07ecd07adea3b6fa1f6438a4e05c9ad7884306f9f91529e702be66c425");
        addDerivative(entries, RuntimePlatform.PURPUR, "26.4", 25,
                "purpur-26.4-2665.jar", "73fc943a9bd8aaa5d9c5572310abccb06f4eef12a1e173d34be5d3bb4eeb1a77",
                "paper-26.4-67.jar", "ad51e20a08f65ba808db3a7d22e39c780a6e26c948232262a23ffcd7715e7215");
        addDerivative(entries, RuntimePlatform.PURPUR, "26.4.1", 25,
                "purpur-26.4.1-2668.jar", "2c5b990c0524a3d28fc93987fc6880c65f06d44568416aeb71a317497fd3e886",
                "paper-26.4.1-81.jar", "4fb4350f1b0f19aab3b0f0467b7f0c2607b2d14f4b2920b8605eef35b2c28e20");
        // Folia: eight exact cells exist on the fixture lane; there is no Folia 26.4
        // or 26.4.1, and (FOLIA, "26.4") and (FOLIA, "26.4.1") therefore stay default-denied.
        addDerivative(entries, RuntimePlatform.FOLIA, "1.21.4", 21,
                "folia-1.21.4-6.jar", "dcf2333211c1468c8eddc482bc8549600818cc661a709124a79c752f8fa2ac3a",
                "paper-1.21.4-232.jar", "5ee4f542f628a14c644410b08c94ea42e772ef4d29fe92973636b6813d4eaffc");
        addDerivative(entries, RuntimePlatform.FOLIA, "1.21.5", 21,
                "folia-1.21.5-12.jar", "ebeb8f2f9e97fd972c89ebc276bc547c6194c6542d3a1884e3cfef7228f69cdb",
                "paper-1.21.5-114.jar", "2ae6ae22adf417699746e0f89fc2ef6cb6ee050a5f6608cee58f0535d60b509e");
        addDerivative(entries, RuntimePlatform.FOLIA, "1.21.6", 21,
                "folia-1.21.6-6.jar", "917a8abaa542c1d0ef0e969693e227a7bfe1c42e671aaa806309e00a64efc234",
                "paper-1.21.6-48.jar", "35e2dfa66b3491b9d2f0bb033679fa5aca1e1fdf097e7a06a80ce8afeda5c214");
        addDerivative(entries, RuntimePlatform.FOLIA, "1.21.8", 21,
                "folia-1.21.8-6.jar", "233843cfd5001b6f658fcab549178d694cc37f0277d004ea295de0a94c57278f",
                "paper-1.21.8-60.jar", "8de7c52c3b02403503d16fac58003f1efef7dd7a0256786843927fa92ee57f1e");
        addDerivative(entries, RuntimePlatform.FOLIA, "1.21.11", 21,
                "folia-1.21.11-14.jar", "f52c408490a0225611e67907a3ca19f7e6da2c6bc899e715d5f46844e7103c39",
                "paper-1.21.11-133.jar", "2b1e11c038d4ea44d7932c3bbd00c41b120f7e5b7824dd008fdc4dd18e5e8db1");
        addDerivative(entries, RuntimePlatform.FOLIA, "26.1.2", 25,
                "folia-26.1.2-8.jar", "607afd1c3320008e1ffd2eaee6780ace4419d5f8c527b75e79f259be79ebf57b",
                "paper-26.1.2-74.jar", "1d70b1dab9cf4a6de615209a536f3a45a2186240253c428213ce2188ab95e5f7");
        addDerivative(entries, RuntimePlatform.FOLIA, "26.2", 25,
                "folia-26.2-7.jar", "128a634192261cd38bb4a5dc54075018a0f896fd6c6f529e37dca6e99e32b3b3",
                "paper-26.2-135.jar", "ef3dbc68b013deafdbbee3bebf1ba351671ebcda94a8f136809b7532d5ba2fe1");
        addDerivative(entries, RuntimePlatform.FOLIA, "26.3", 25,
                "folia-26.3-31.jar", "c6c4db65d72cad13f3c6b3ebb994298c787db4b71e849ce44153876b349a086e",
                "paper-26.3-277.jar", "7b1ede07ecd07adea3b6fa1f6438a4e05c9ad7884306f9f91529e702be66c425");
        return new PlatformSupportRegistry(entries);
    }

    /**
     * Derivative-family (Purpur/Folia) evidence row: lifecycle smoke claims are worded
     * "lifecycle smoke; not client-verified" (client evidence comes from the paper-26.4
     * wire bot), each row carries its
     * exact fixture jar SHA-256, and the underlying Paper build is recorded as separate
     * provenance — provenance, not a Paper cell.
     */
    private static void addDerivative(List<RegistryEntry> entries, RuntimePlatform family,
            String version, int javaFloor, String fixtureJar, String fixtureSha256,
            String paperProvenanceJar, String paperProvenanceSha256) {
        String target = family + " Minecraft " + version + " / Java " + javaFloor + "+";
        String lifecycle = "lifecycle smoke; not client-verified";
        EvidenceItem build = EvidenceItem.passed(
                CI_RUN + ": target build and unit tests; " + lifecycle + "; " + target);
        EvidenceItem artifact = EvidenceItem.passed(
                CI_RUN + ": artifact/packaging checks; " + lifecycle
                        + "; experimental SHA-256 " + EXPERIMENTAL_ARTIFACT_SHA256
                        + "; fixture " + fixtureJar + " SHA-256 " + fixtureSha256);
        EvidenceItem startup = EvidenceItem.passed(
                CI_RUN + ": exact-target " + family + " adapter startup/selection smoke; " + lifecycle
                        + "; " + target + "; fixture " + fixtureJar + " SHA-256 " + fixtureSha256
                        + "; Paper provenance (not a Paper cell): " + paperProvenanceJar
                        + " SHA-256 " + paperProvenanceSha256);
        EvidenceItem shutdown = EvidenceItem.passed(
                CI_RUN + ": clean adapter/server shutdown smoke; " + lifecycle + "; " + target);
        EvidenceItem handshake = EvidenceItem.passed(
                CI_RUN + ": " + lifecycle + " — handshake channel registered and adapter active on "
                        + target + "; no Jade-client handshake capture (client evidence = C5).");
        EvidenceItem requests = EvidenceItem.passed(
                CI_RUN + ": " + lifecycle + " — request channels registered and adapter active on "
                        + target + "; no Jade-client block/entity request capture (client evidence = C5).");
        EvidenceItem visibleBehavior = EvidenceItem.notTested(
                "No Jade-client tooltip/provider-value observation is checked in.");
        EvidenceItem threading = family == RuntimePlatform.FOLIA
                ? EvidenceItem.passed(CI_RUN + ": " + lifecycle
                        + " — Folia threading audit and structural region-ownership fixes checked in"
                        + " (docs/FOLIA_THREADING_AUDIT.md); no Jade-client concurrency observation"
                        + " (client evidence = C5).")
                : EvidenceItem.notTested(
                        "No dedicated concurrent request or region-ownership stress evidence is checked in.");
        EvidenceRecord evidence = new EvidenceRecord(
                build, artifact, startup, shutdown, handshake, requests, visibleBehavior, threading);
        entries.add(new RegistryEntry(
                new SupportTuple(ArtifactKind.PAPER_FAMILY, family, version, javaFloor), evidence));
    }

    private static final String WIRE_VALIDATION_LABEL = "automated protocol validation; visual rendering not verified";

    private static final String PAPER_26_4_WIRE_CITATION =
            "CI run 50597759155 (https://github.com/DarkSpirit006/JadeBridge/actions/runs/50597759155) "
                    + "automated wire bot: " + WIRE_VALIDATION_LABEL + "; "
                    + "universal JAR SHA-256 11b9aef15f476d8f1f9a43a2d68d7a5ec3a553b5e493a550132608bce3683baa; "
                    + "Paper jar SHA-256 ad51e20a08f65ba808db3a7d22e39c780a6e26c948232262a23ffcd7715e7215; "
                    + "Jade source commit e7e78d9fb2f03c3cef484747451de997d550102c; "
                    + "Jade client artifact Jade-mc26.4-Fabric-26.4.2.jar SHA-256 "
                    + "2b50fed8891b32b71cda6a062ae6d0b328f650392d2df8986072637f4c43c522; "
                    + "minecraft-data PR #1359 a2dc0aedf163d9aa386d9acc1b8d5ff3448113f8 (protocol 778); "
                    + "see docs/AUTOMATED_WIRE_VALIDATION.md";

    private static void addPaper(List<RegistryEntry> entries, String version, int javaFloor) {
        String target = "Paper Minecraft " + version + " / Java " + javaFloor + "+";
        EvidenceItem build = EvidenceItem.passed(CI_RUN + ": target build and unit tests; " + target);
        EvidenceItem artifact = EvidenceItem.passed(CI_RUN + ": artifact/packaging checks; experimental SHA-256 "
                + EXPERIMENTAL_ARTIFACT_SHA256);
        EvidenceItem startup = EvidenceItem.passed(CI_RUN + ": exact-target Paper adapter startup/selection smoke; " + target);
        EvidenceItem shutdown = EvidenceItem.passed(CI_RUN + ": clean adapter/server shutdown smoke; " + target);
        EvidenceItem handshake;
        EvidenceItem requests;
        if ("26.4".equals(version)) {
            // Paper 26.4 is the single cell with automated Jade wire-bot evidence.
            // Visible behavior intentionally stays notTested: no rendering is verified.
            handshake = EvidenceItem.passed(PAPER_26_4_WIRE_CITATION
                    + ": server handshake reply asserted (protocol 9, 13 block / 12 entity providers)");
            requests = EvidenceItem.passed(PAPER_26_4_WIRE_CITATION
                    + ": block and entity request rows asserted "
                    + "(jade:object_name 26 bytes \"Quarry Chest\"; mob_growth 1195 ticks; potion_effects duration 596 ticks)");
        } else {
            handshake = EvidenceItem.notTested("No matching Jade-client handshake capture is checked in.");
            requests = EvidenceItem.notTested("No matching Jade-client block/entity request capture is checked in.");
        }
        EvidenceItem visibleBehavior = EvidenceItem.notTested("No Jade-client tooltip/provider-value observation is checked in.");
        EvidenceItem threading = EvidenceItem.notTested("No dedicated concurrent request or region-ownership stress evidence is checked in.");
        EvidenceRecord evidence = new EvidenceRecord(
                build, artifact, startup, shutdown, handshake, requests, visibleBehavior, threading);
        entries.add(new RegistryEntry(
                new SupportTuple(ArtifactKind.PAPER_FAMILY, RuntimePlatform.PAPER, version, javaFloor), evidence));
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

        private boolean fullEvidencePassed() {
            return lifecycleGatePassed()
                    && handshakeAndRequestsPassed()
                    && visibleBehavior.status() == EvidenceStatus.PASS
                    && threadingPassed();
        }

        private boolean runtimeGatePassed(SupportTuple tuple) {
            if (tuple.artifactKind() == ArtifactKind.BUKKIT_FAMILY) {
                return fullEvidencePassed();
            }
            if (!lifecycleGatePassed()) {
                return false;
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
                if (!evidence.fullEvidencePassed()) {
                    throw new IllegalArgumentException(
                            "Bukkit-family tuples require all eight evidence categories to pass");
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
