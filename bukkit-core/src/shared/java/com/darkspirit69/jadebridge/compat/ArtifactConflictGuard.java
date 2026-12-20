package com.darkspirit69.jadebridge.compat;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/** Bidirectional plugin-name marker checks that avoid loading the other artifact's classes. */
public final class ArtifactConflictGuard {
    public static final String BUKKIT_PLUGIN_NAME = "JadeBridgeBukkit";
    /** Pre-rename install name; still flagged so upgrades carry a migration message. */
    public static final String LEGACY_PLUGIN_NAME = "JadeBridgeExperimental";
    public static final List<String> PAPER_PLUGIN_NAMES =
            List.of("JadeBridge", LEGACY_PLUGIN_NAME, "JadeBridgeRuntime");

    private ArtifactConflictGuard() {}

    private static String legacyInstallConflict(String lane) {
        return "A pre-existing " + LEGACY_PLUGIN_NAME + " install was found: remove plugins/"
                + LEGACY_PLUGIN_NAME + "/ before installing JadeBridge, which now installs as "
                + "plugins/JadeBridge/; " + lane + " was not enabled.";
    }

    public static String bukkitEntryRejection(Predicate<String> installedPlugin) {
        Objects.requireNonNull(installedPlugin, "installedPlugin");
        if (installedPlugin.test(LEGACY_PLUGIN_NAME)) {
            return legacyInstallConflict("JadeBridgeBukkit");
        }
        for (String paperPlugin : PAPER_PLUGIN_NAMES) {
            if (installedPlugin.test(paperPlugin)) {
                return "Conflicting JadeBridge Paper-family artifact '" + paperPlugin
                        + "' is installed. Remove one artifact; JadeBridgeBukkit was not enabled.";
            }
        }
        return null;
    }

    public static String paperEntryRejection(Predicate<String> installedPlugin) {
        Objects.requireNonNull(installedPlugin, "installedPlugin");
        if (installedPlugin.test(BUKKIT_PLUGIN_NAME)) {
            return "Conflicting JadeBridge Bukkit-family artifact '" + BUKKIT_PLUGIN_NAME
                    + "' is installed. Remove one artifact; the Paper-family artifact was not enabled.";
        }
        if (installedPlugin.test(LEGACY_PLUGIN_NAME)) {
            return legacyInstallConflict("the Paper-family artifact");
        }
        return null;
    }
}
