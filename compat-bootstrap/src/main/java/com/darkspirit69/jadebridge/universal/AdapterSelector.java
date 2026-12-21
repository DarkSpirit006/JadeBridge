package com.darkspirit69.jadebridge.universal;

import java.util.Optional;

/** Exact allow-list. Entries select only their named adapter; Jade client behavior remains unverified. */
public final class AdapterSelector {
    public static final String MINECRAFT_1210_ADAPTER =
            "com.darkspirit69.jadebridge.adapter.mc1_21_0.Paper1210LegacyAdapter";
    public static final String MINECRAFT_1211_ADAPTER =
            "com.darkspirit69.jadebridge.adapter.mc1_21_1.Paper1211LegacyAdapter";
    public static final String MINECRAFT_1213_ADAPTER =
            "com.darkspirit69.jadebridge.adapter.mc1_21_3.Paper1213LegacyAdapter";
    private static final java.util.Map<String, String> MINECRAFT_1214_TO_12111_ADAPTERS = java.util.Map.ofEntries(
            java.util.Map.entry("1.21.4", "com.darkspirit69.jadebridge.adapter.mc1_21_4.Paper1214Adapter"),
            java.util.Map.entry("1.21.5", "com.darkspirit69.jadebridge.adapter.mc1_21_5.Paper1215Adapter"),
            java.util.Map.entry("1.21.6", "com.darkspirit69.jadebridge.adapter.mc1_21_6.Paper1216Adapter"),
            java.util.Map.entry("1.21.7", "com.darkspirit69.jadebridge.adapter.mc1_21_7.Paper1217Adapter"),
            java.util.Map.entry("1.21.8", "com.darkspirit69.jadebridge.adapter.mc1_21_8.Paper1218Adapter"),
            java.util.Map.entry("1.21.9", "com.darkspirit69.jadebridge.adapter.mc1_21_9.Paper1219Adapter"),
            java.util.Map.entry("1.21.10", "com.darkspirit69.jadebridge.adapter.mc1_21_10.Paper12110Adapter"),
            java.util.Map.entry("1.21.11", "com.darkspirit69.jadebridge.adapter.mc1_21_11.Paper12111Adapter"));
    public static final String MINECRAFT_26X_PAYLOAD_ADAPTER =
            "com.darkspirit69.jadebridge.universal.PaperTargetJarAdapter";
    public static final String MINECRAFT_264_ADAPTER =
            "com.darkspirit69.jadebridge.adapter.mc26_4.Paper264Adapter";

    private AdapterSelector() {
    }

    public static Optional<AdapterSelection> select(
            String minecraftVersion,
            String serverName,
            String serverVersion,
            int javaFeature) {
        ServerPlatform platform = ServerPlatform.detect(serverName, serverVersion);
        if ("1.21".equals(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature >= 21) {
            return Optional.of(new AdapterSelection(
                    "1.21", ServerPlatform.PAPER, 21, MINECRAFT_1210_ADAPTER));
        }
        if ("1.21.1".equals(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature >= 21) {
            return Optional.of(new AdapterSelection(
                    "1.21.1", ServerPlatform.PAPER, 21, MINECRAFT_1211_ADAPTER));
        }
        if ("1.21.3".equals(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature >= 21) {
            return Optional.of(new AdapterSelection(
                    "1.21.3", ServerPlatform.PAPER, 21, MINECRAFT_1213_ADAPTER));
        }
        String modernLegacyAdapter = MINECRAFT_1214_TO_12111_ADAPTERS.get(minecraftVersion);
        if (modernLegacyAdapter != null && platform == ServerPlatform.PAPER && javaFeature >= 21) {
            return Optional.of(new AdapterSelection(minecraftVersion, ServerPlatform.PAPER, 21, modernLegacyAdapter));
        }
        if (isEmbedded26Target(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature >= 25) {
            return Optional.of(new AdapterSelection(
                    minecraftVersion, ServerPlatform.PAPER, 25, MINECRAFT_26X_PAYLOAD_ADAPTER));
        }
        if (("26.4".equals(minecraftVersion) || "26.4.1".equals(minecraftVersion))
                && platform == ServerPlatform.PAPER && javaFeature >= 25) {
            return Optional.of(new AdapterSelection(
                    minecraftVersion, ServerPlatform.PAPER, 25, MINECRAFT_264_ADAPTER));
        }

        // All non-Paper mappings, other versions, and unexpected Java versions fail closed.
        return Optional.empty();
    }

    /**
     * Registry-gated derivative-family selection for the universal bootstrap's fallback path.
     * The exact Paper-lane {@link #select} contract is unchanged; Purpur and Folia cells are
     * selected only when {@link com.darkspirit69.jadebridge.compat.PlatformSupportRegistry}
     * allows the exact (family, Minecraft version, Java) tuple. Every other family, version,
     * and Java combination fails closed with no tuple.
     */
    public static Optional<AdapterSelection> selectQualified(
            String minecraftVersion,
            String serverName,
            String serverVersion,
            int javaFeature) {
        ServerPlatform platform = ServerPlatform.detect(serverName, serverVersion);
        com.darkspirit69.jadebridge.compat.RuntimePlatform family = switch (platform) {
            case PURPUR -> com.darkspirit69.jadebridge.compat.RuntimePlatform.PURPUR;
            case FOLIA -> com.darkspirit69.jadebridge.compat.RuntimePlatform.FOLIA;
            default -> null;
        };
        if (family == null) {
            return Optional.empty();
        }
        if (!com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.current()
                .allows(family, minecraftVersion, javaFeature)) {
            return Optional.empty();
        }
        // Resolve the exact adapter and Java floor through the unchanged Paper-lane catalogue,
        // then re-tag the selection with the running derivative family.
        return select(minecraftVersion, "Paper", "Paper " + minecraftVersion, javaFeature)
                .map(paperLane -> new AdapterSelection(
                        paperLane.minecraftVersion(), platform, paperLane.minimumJava(),
                        paperLane.implementationClass()));
    }

    private static boolean is26Target(String minecraftVersion) {
        return "26.1.2".equals(minecraftVersion) || "26.2".equals(minecraftVersion)
                || "26.3".equals(minecraftVersion) || "26.4".equals(minecraftVersion)
                || "26.4.1".equals(minecraftVersion);
    }

    private static boolean isEmbedded26Target(String minecraftVersion) {
        return "26.1.2".equals(minecraftVersion) || "26.2".equals(minecraftVersion)
                || "26.3".equals(minecraftVersion);
    }

    public static String unsupportedReason(
            String minecraftVersion,
            String serverName,
            int javaFeature) {
        ServerPlatform platform = ServerPlatform.detect(serverName, "");
        if (("1.21".equals(minecraftVersion) || "1.21.1".equals(minecraftVersion)
                || "1.21.3".equals(minecraftVersion) || MINECRAFT_1214_TO_12111_ADAPTERS.containsKey(minecraftVersion))
                && platform == ServerPlatform.PAPER && javaFeature < 21) {
            return "The Minecraft " + minecraftVersion
                    + " Paper adapter requires Java 21 or newer (found Java "
                    + javaFeature + ").";
        }
        if (is26Target(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature < 25) {
            return "The Minecraft " + minecraftVersion
                    + " Paper adapter requires Java 25 or newer (found Java " + javaFeature + ").";
        }
        return "No JadeBridge adapter for Minecraft " + minecraftVersion + " on "
                + platform + ". Selectable combinations are 1.21, 1.21.1, and 1.21.3 through 1.21.11 Paper/Java 21+, "
                + "and 26.1.2, 26.2, 26.3, 26.4, and 26.4.1 Paper/Java 25+; qualified derivative cells are "
                + "Purpur (those same 16 versions, same Java floors) and Folia (1.21.4, 1.21.5, 1.21.6, "
                + "1.21.8, 1.21.11, 26.1.2, 26.2, and 26.3 — no Folia 26.4 or 26.4.1), selected only through the "
                + "exact registry tuples. Jade client handshakes, "
                + "requests, and tooltips remain unverified.";
    }
}
