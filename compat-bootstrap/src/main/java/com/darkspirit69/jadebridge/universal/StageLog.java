package com.darkspirit69.jadebridge.universal;

import java.util.logging.Level;
import org.bukkit.plugin.Plugin;

/**
 * One shared, greppable stage-line format for enable/join/handshake/request
 * diagnosis (C10 Part 1). Every era emits byte-identical line shapes so logs
 * are version-comparable:
 *
 * <pre>
 * [JadeBridge stage] enable config loaded: ...
 * [JadeBridge stage] player JOIN received: ...
 * [JadeBridge stage] request REJECTED: ...
 * </pre>
 *
 * <p>Enable/per-player/per-request lines are debug-gated through the era's
 * effective debug flag ({@code /jadebridge debug on}); failure lines (rejected
 * requests, failed handshakes, enable errors) are always on so the live-vs-CI
 * gap can never be silent. Off stays quiet.
 */
public final class StageLog {

    /** Greppable tag; identical on every era and Minecraft version. */
    public static final String TAG = "JadeBridge stage";

    private StageLog() {
    }

    /** Debug-gated stage line: {@code [JadeBridge stage] <stage>: <detail>}. */
    public static void debug(Plugin plugin, boolean debugOn, String stage, String detail) {
        if (!debugOn || plugin == null) {
            return;
        }
        plugin.getLogger().info(TAG + " " + stage + ": " + detail);
    }

    /** Always-on informational stage line. */
    public static void info(Plugin plugin, String stage, String detail) {
        if (plugin != null) {
            plugin.getLogger().info(TAG + " " + stage + ": " + detail);
        }
    }

    /**
     * Always-on failure stage line. The full throwable is logged, never only its
     * message — a swallowed cause is exactly what Part 2 exists to eliminate.
     */
    public static void failure(Plugin plugin, String stage, String detail, Throwable error) {
        if (plugin == null) {
            return;
        }
        if (error == null) {
            plugin.getLogger().warning(TAG + " " + stage + ": " + detail);
        } else {
            plugin.getLogger().log(Level.WARNING, TAG + " " + stage + ": " + detail, error);
        }
    }
}
