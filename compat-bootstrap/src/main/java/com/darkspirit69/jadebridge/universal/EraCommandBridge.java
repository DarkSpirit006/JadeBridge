package com.darkspirit69.jadebridge.universal;

import java.util.List;
import org.bukkit.entity.Player;

/**
 * Per-era data and actions for the universal /jadebridge command tree.
 *
 * <p>Implementations live inside each era's own module and compile against that
 * era's exact server API, so every method here links on the oldest runtime the
 * implementing class executes on (C8 cross-era discipline). The no-op
 * {@link #UNAVAILABLE} default keeps eras that expose no counters honest instead
 * of inventing them.
 */
public interface EraCommandBridge {

    /** Fallback when an adapter exposes no era data at all. */
    EraCommandBridge UNAVAILABLE = new EraCommandBridge() {
        @Override
        public String eraLabel() {
            return "era data unavailable";
        }
    };

    /** Short honest era label, e.g. {@code legacy-ping-2 (Jade 15.11.x)}. */
    String eraLabel();

    /** Players with a completed Jade handshake; {@code -1} when the era does not track sessions. */
    default int activeSessions() {
        return -1;
    }

    /** Advertised block provider ids; {@code null} when the era does not track providers. */
    default List<String> blockProviderIds() {
        return null;
    }

    /** Advertised entity provider ids; {@code null} when the era does not track providers. */
    default List<String> entityProviderIds() {
        return null;
    }

    /** Registered block providers in the era's catalog; {@code -1} when unknown. */
    default int blockProviderCount() {
        List<String> ids = blockProviderIds();
        return ids == null ? -1 : ids.size();
    }

    /** Registered entity providers in the era's catalog; {@code -1} when unknown. */
    default int entityProviderCount() {
        List<String> ids = entityProviderIds();
        return ids == null ? -1 : ids.size();
    }

    /** Runs the era's reload action; {@code false} when the era has nothing to reload. */
    default boolean reload() {
        return false;
    }

    /** Debug flag state as {@code "on"}/{@code "off"}; {@code null} when the era has no debug flag. */
    default String debugState() {
        return null;
    }

    /** Sets the era's debug flag; {@code false} when the era has no debug flag. */
    default boolean setDebug(boolean enabled) {
        return false;
    }

    /**
     * Opens the chest status GUI on the player's own scheduler (Folia-safe).
     * Returns {@code false} when this era has no GUI opener; callers then fall
     * back to the text form. Implemented per era against that era's inventory API.
     */
    default boolean openStatusGui(Player player, StatusModel model) {
        return false;
    }
}
