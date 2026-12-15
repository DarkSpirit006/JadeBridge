package com.darkspirit69.jadebridge.protocol;

import java.util.Map;

/**
 * Jade's handshake protocol numbers and the legacy server-ping ranges.
 * Deliberately independent of Minecraft classes so the cutoff table can be
 * tested without bootstrapping NMS.
 */
public final class JadeWireVersion {

    private static final Map<String, String> MODERN_HANDSHAKES = Map.ofEntries(
            Map.entry("1.21.4", "7"),
            Map.entry("1.21.5", "7"),
            Map.entry("1.21.6", "8"),
            Map.entry("1.21.7", "8"),
            Map.entry("1.21.8", "8"),
            Map.entry("1.21.9", "9"),
            Map.entry("1.21.10", "9"),
            Map.entry("1.21.11", "9"),
            Map.entry("26.1.2", "9"),
            Map.entry("26.2", "9"),
            Map.entry("26.3", "9"),
            Map.entry("26.4", "9"));

    private JadeWireVersion() {
    }

    /**
     * Returns Jade's client-handshake protocol, or {@code null} when that client
     * uses the older server_ping_v1 path (1.21 through 1.21.3).
     */
    public static String handshakeProtocol(String minecraftVersion) {
        return MODERN_HANDSHAKES.get(minecraftVersion);
    }

    public static boolean usesLegacyServerPing(String minecraftVersion) {
        return "1.21".equals(minecraftVersion)
                || "1.21.1".equals(minecraftVersion)
                || "1.21.3".equals(minecraftVersion);
    }
}
