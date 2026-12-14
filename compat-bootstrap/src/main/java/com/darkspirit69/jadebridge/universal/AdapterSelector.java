package com.darkspirit69.jadebridge.universal;

import java.util.Optional;

/** Experimental exact allow-list. Entries select only their named adapter; Jade client behavior remains unverified. */
public final class AdapterSelector {
    public static final String MINECRAFT_1211_ADAPTER =
            "com.darkspirit69.jadebridge.adapter.mc1_21_1.Paper1211LegacyAdapter";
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
        if ("1.21.1".equals(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature >= 21) {
            return Optional.of(new AdapterSelection(
                    "1.21.1", ServerPlatform.PAPER, 21, MINECRAFT_1211_ADAPTER));
        }
        if ("26.4".equals(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature >= 25) {
            return Optional.of(new AdapterSelection(
                    "26.4", ServerPlatform.PAPER, 25, MINECRAFT_264_ADAPTER));
        }

        // All non-Paper mappings, other versions, and unexpected Java versions fail closed.
        return Optional.empty();
    }

    public static String unsupportedReason(
            String minecraftVersion,
            String serverName,
            int javaFeature) {
        ServerPlatform platform = ServerPlatform.detect(serverName, "");
        if ("1.21.1".equals(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature < 21) {
            return "The experimental Minecraft 1.21.1 Paper adapter requires Java 21 or newer (found Java "
                    + javaFeature + ").";
        }
        if ("26.4".equals(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature < 25) {
            return "The experimental Minecraft 26.4 Paper adapter requires Java 25 or newer (found Java "
                    + javaFeature + ").";
        }
        return "No experimental JadeBridge adapter for Minecraft " + minecraftVersion + " on "
                + platform + ". Only 1.21.1 Paper/Java 21+ and 26.4 Paper/Java 25+ are selectable; "
                + "those combinations have passed CI startup/selection/shutdown smoke only. Jade client "
                + "handshakes, requests, and tooltips remain unverified.";
    }
}
