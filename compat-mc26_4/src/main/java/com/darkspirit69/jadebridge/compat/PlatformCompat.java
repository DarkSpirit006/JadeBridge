package com.darkspirit69.jadebridge.compat;

/**
 * Minecraft 26.4 / Jade 26.4.x compatibility bridge facade: the per-target API
 * surface over the version-identical helpers in {@link PlatformCompatSupport} (one
 * shared source tree compiled by the 26.3 and 26.4 targets against their own server
 * APIs).
 */
public final class PlatformCompat extends PlatformCompatSupport {

    private PlatformCompat() {
    }

    public static String targetMinecraftVersion() {
        return "26.4";
    }

    /** Exact accepted versions for this target: explicit strings, never ranges or prefixes. */
    public static java.util.Set<String> targetMinecraftVersions() {
        return java.util.Set.of("26.4", "26.4.1");
    }
}
