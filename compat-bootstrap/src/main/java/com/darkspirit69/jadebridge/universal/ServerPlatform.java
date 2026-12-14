package com.darkspirit69.jadebridge.universal;

import java.util.Locale;

/** Bukkit-only server identity classification; intentionally contains no Paper/NMS types. */
public enum ServerPlatform {
    PAPER,
    PURPUR,
    FOLIA,
    SPIGOT,
    CRAFTBUKKIT,
    UNKNOWN;

    public static ServerPlatform detect(String name, String version) {
        String identity = ((name == null ? "" : name) + " " + (version == null ? "" : version))
                .toLowerCase(Locale.ROOT);
        if (identity.contains("folia")) {
            return FOLIA;
        }
        if (identity.contains("purpur")) {
            return PURPUR;
        }
        if (name != null && "paper".equalsIgnoreCase(name.trim())) {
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
}
