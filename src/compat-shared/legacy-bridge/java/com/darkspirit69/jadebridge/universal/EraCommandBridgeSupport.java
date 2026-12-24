package com.darkspirit69.jadebridge.universal;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Shared {@link EraCommandBridge} bodies for adapters whose debug flag and
 * status GUI are backed by the same Bukkit config file and player scheduler.
 *
 * <p>These three method bodies were duplicated verbatim in
 * {@code Paper1210LegacyAdapter} and {@code Paper1216Adapter} (CodeFactor
 * "Duplicate 24 lines"). The duplicated region contains no era-specific NMS
 * at all — only Bukkit config calls and the Paper/Folia player entity
 * scheduler — so the skeleton lives here as one copy and each era hook
 * passes its own plugin instance. Adapters whose debug state comes from a
 * different mechanism (for example {@code Paper264Adapter}'s {@code Settings}
 * bridge) keep their own overrides.
 */
public final class EraCommandBridgeSupport {

    private EraCommandBridgeSupport() {
    }

    /** {@code "on"}/{@code "off"} from the era plugin's config.yml debug flag; {@code null} when no plugin. */
    public static String debugState(JavaPlugin plugin) {
        if (plugin == null) {
            return null;
        }
        return plugin.getConfig().getBoolean("debug", false) ? "on" : "off";
    }

    /**
     * Sets the era plugin's debug flag and persists it to config.yml so the
     * flag survives restarts (C10 Part 1: debug works on every era).
     *
     * @return {@code false} when the era has no plugin to persist into
     */
    public static boolean setDebug(JavaPlugin plugin, boolean enabled) {
        if (plugin == null) {
            return false;
        }
        plugin.getConfig().set("debug", enabled);
        plugin.saveConfig();
        return true;
    }

    /**
     * Opens the chest status GUI on the player's own scheduler (Folia-safe on
     * Paper and Folia alike). Returns {@code false} when the era has no plugin,
     * no player, or the scheduler rejects the task — callers then fall back to
     * the text form.
     */
    public static boolean openStatusGui(JavaPlugin plugin, Player player, StatusModel model) {
        if (plugin == null || player == null) {
            return false;
        }
        try {
            player.getScheduler().run(plugin, task -> {
                if (player.isOnline()) {
                    StatusGui.openNow(player, model);
                }
            }, null);
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }
}
