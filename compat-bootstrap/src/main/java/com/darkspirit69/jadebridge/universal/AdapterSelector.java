package com.darkspirit69.jadebridge.universal;

import java.util.Optional;

/** Experimental exact allow-list. Entries select only their named adapter; Jade client behavior remains unverified. */
public final class AdapterSelector {
    public static final String MINECRAFT_1210_ADAPTER =
            "com.darkspirit69.jadebridge.adapter.mc1_21_0.Paper1210LegacyAdapter";
    public static final String MINECRAFT_1211_ADAPTER =
            "com.darkspirit69.jadebridge.adapter.mc1_21_1.Paper1211LegacyAdapter";
    public static final String MINECRAFT_1213_ADAPTER =
            "com.darkspirit69.jadebridge.adapter.mc1_21_3.Paper1213LegacyAdapter";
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
        if (isEmbedded26Target(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature >= 25) {
            return Optional.of(new AdapterSelection(
                    minecraftVersion, ServerPlatform.PAPER, 25, MINECRAFT_26X_PAYLOAD_ADAPTER));
        }
        if ("26.4".equals(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature >= 25) {
            return Optional.of(new AdapterSelection(
                    "26.4", ServerPlatform.PAPER, 25, MINECRAFT_264_ADAPTER));
        }

        // All non-Paper mappings, other versions, and unexpected Java versions fail closed.
        return Optional.empty();
    }

    private static boolean is26Target(String minecraftVersion) {
        return "26.1.2".equals(minecraftVersion) || "26.2".equals(minecraftVersion)
                || "26.3".equals(minecraftVersion) || "26.4".equals(minecraftVersion);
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
        if (("1.21".equals(minecraftVersion) || "1.21.1".equals(minecraftVersion))
                && platform == ServerPlatform.PAPER && javaFeature < 21) {
            return "The experimental Minecraft " + minecraftVersion
                    + " Paper adapter requires Java 21 or newer (found Java "
                    + javaFeature + ").";
        }
        if (is26Target(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature < 25) {
            return "The experimental Minecraft " + minecraftVersion
                    + " Paper adapter requires Java 25 or newer (found Java " + javaFeature + ").";
        }
        return "No experimental JadeBridge adapter for Minecraft " + minecraftVersion + " on "
                + platform + ". Selectable combinations are 1.21, 1.21.1, and 1.21.3 Paper/Java 21+, "
                + "and 26.1.2, 26.2, 26.3, and 26.4 Paper/Java 25+. Jade client handshakes, "
                + "requests, and tooltips remain unverified.";
    }
}
