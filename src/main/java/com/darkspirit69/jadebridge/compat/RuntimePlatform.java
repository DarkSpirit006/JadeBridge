package com.darkspirit69.jadebridge.compat;

import java.util.Locale;

/**
 * JDK-only runtime identification used before touching version-specific Minecraft code.
 * Keep this class free of Bukkit, Paper, Folia, CraftBukkit, and Minecraft references so it
 * can be moved into a Java 21 common bootstrap without creating linkage to a server API.
 */
public enum RuntimePlatform {
    PAPER,
    PURPUR,
    FOLIA,
    SPIGOT,
    CRAFTBUKKIT,
    UNKNOWN;

    /**
     * Classifies the server using only the public Bukkit server name/version strings.
     * Check derivatives first because their version strings can also contain "Paper".
     */
    public static RuntimePlatform detect(String serverName, String serverVersion) {
        String identity = ((serverName == null ? "" : serverName) + " "
                + (serverVersion == null ? "" : serverVersion)).toLowerCase(Locale.ROOT);
        if (identity.contains("folia")) {
            return FOLIA;
        }
        if (identity.contains("purpur")) {
            return PURPUR;
        }
        if (identity.contains("paper")) {
            return PAPER;
        }
        if (identity.contains("spigot")) {
            return SPIGOT;
        }
        if (identity.contains("craftbukkit")) {
            return CRAFTBUKKIT;
        }
        return UNKNOWN;
    }

    /**
     * The current plugin descriptor and implementation are Paper-family only.
     * Spigot/CraftBukkit support requires separate mapping and lifecycle work.
     */
    public boolean isSupportedByCurrentPlugin() {
        return this == PAPER || this == PURPUR || this == FOLIA;
    }

    /** Exact target comparison; deliberately does not treat minor or patch families as interchangeable. */
    public static boolean matchesMinecraftVersion(String targetVersion, String runningVersion) {
        return targetVersion != null && targetVersion.equals(runningVersion);
    }
}
