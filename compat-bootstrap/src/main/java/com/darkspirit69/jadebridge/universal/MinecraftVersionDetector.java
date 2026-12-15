package com.darkspirit69.jadebridge.universal;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts exact Minecraft version using Bukkit API strings shared by Spigot and Paper. */
public final class MinecraftVersionDetector {
    private static final Pattern MC_VERSION = Pattern.compile("\\(MC: ([^)]+)\\)");
    private static final Pattern VERSION = Pattern.compile("\\d+\\.\\d+(?:\\.\\d+)?");

    private MinecraftVersionDetector() {
    }

    public static String detect(String bukkitVersion, String serverVersion) {
        if (serverVersion != null) {
            Matcher matcher = MC_VERSION.matcher(serverVersion);
            if (matcher.find()) {
                String value = matcher.group(1).trim();
                if (VERSION.matcher(value).matches()) {
                    return value;
                }
            }
        }
        if (bukkitVersion != null) {
            String value = bukkitVersion.split("-R", 2)[0].trim();
            if (VERSION.matcher(value).matches()) {
                return value;
            }
        }
        return "unknown";
    }
}
