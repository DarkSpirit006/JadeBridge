package com.darkspirit69.jadebridge.universal;

import java.util.Optional;

/** Exact allow-list. Add a row only after its adapter and runtime mapping have been verified. */
public final class AdapterSelector {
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
        if ("26.4".equals(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature >= 25) {
            return Optional.of(new AdapterSelection(
                    "26.4", ServerPlatform.PAPER, 25, MINECRAFT_264_ADAPTER));
        }

        // 1.21.1 and other platforms are deliberately unavailable until their mapping,
        // protocol implementation, and real-server tests exist.
        return Optional.empty();
    }

    public static String unsupportedReason(
            String minecraftVersion,
            String serverName,
            int javaFeature) {
        ServerPlatform platform = ServerPlatform.detect(serverName, "");
        if ("26.4".equals(minecraftVersion) && platform == ServerPlatform.PAPER && javaFeature < 25) {
            return "Minecraft 26.4 Paper adapter requires Java 25 or newer (found Java " + javaFeature + ").";
        }
        return "No verified JadeBridge adapter for Minecraft " + minecraftVersion + " on "
                + platform + ". Experimental support is limited to Minecraft 26.4 on Paper with Java 25+.";
    }
}
