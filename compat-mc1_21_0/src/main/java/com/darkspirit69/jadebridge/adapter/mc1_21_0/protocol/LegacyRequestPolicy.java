package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Shared, deterministic admission/reach policy used by the Paper listener and tests. */
public final class LegacyRequestPolicy {
    public static final int MAX_PACKET_BYTES = 32 * 1024;
    public static final int REQUESTS_PER_SECOND = 20;
    private final Map<UUID, Window> blockWindows = new ConcurrentHashMap<>();
    private final Map<UUID, Window> entityWindows = new ConcurrentHashMap<>();

    /** Block and entity requests have separate Jade-compatible per-player limits. */
    public boolean admit(UUID playerId, int payloadBytes, boolean handshaken,
                         boolean receiveChannelRegistered, long nowMillis) {
        return admit(playerId, payloadBytes, handshaken, receiveChannelRegistered, nowMillis, blockWindows);
    }

    public boolean admitEntity(UUID playerId, int payloadBytes, boolean handshaken,
                               boolean receiveChannelRegistered, long nowMillis) {
        return admit(playerId, payloadBytes, handshaken, receiveChannelRegistered, nowMillis, entityWindows);
    }

    private static boolean admit(UUID playerId, int payloadBytes, boolean handshaken,
                                 boolean receiveChannelRegistered, long nowMillis,
                                 Map<UUID, Window> windows) {
        if (playerId == null || payloadBytes <= 0 || payloadBytes > MAX_PACKET_BYTES || !handshaken
                || !receiveChannelRegistered) {
            return false;
        }
        Window window = windows.computeIfAbsent(playerId, ignored -> new Window(nowMillis));
        synchronized (window) {
            if (nowMillis - window.startMillis >= 1_000L || nowMillis < window.startMillis) {
                window.startMillis = nowMillis;
                window.requests = 0;
            }
            if (window.requests >= REQUESTS_PER_SECOND) {
                return false;
            }
            window.requests++;
            return true;
        }
    }

    /** Mirrors Jade's distance slack but never loads an unloaded target chunk. */
    public static boolean canReadBlock(double distanceSquared, double interactionRange, boolean chunkLoaded) {
        return withinReach(distanceSquared, interactionRange) && chunkLoaded;
    }

    /**
     * Conservative server-side visibility gate shared with the later experimental adapters.
     * Hidden targets are readable only when they are living and have visible armor; client-supplied
     * hit data never determines target visibility.
     */
    public static boolean isTargetVisible(boolean removed, boolean spectator, boolean ridingPlayer,
                                          boolean unpickableDragon, boolean invisible,
                                          boolean living, boolean hasArmor) {
        if (removed || spectator || ridingPlayer || unpickableDragon) {
            return false;
        }
        return !invisible || (living && hasArmor);
    }

    /** Entity ids are resolved only in the player's current loaded server level. */
    public static boolean canReadEntity(double distanceSquared, double interactionRange,
                                        boolean entityLoaded, boolean entityRemoved, boolean targetable) {
        return entityLoaded && !entityRemoved && targetable && withinReach(distanceSquared, interactionRange);
    }

    private static boolean withinReach(double distanceSquared, double interactionRange) {
        if (!Double.isFinite(distanceSquared) || distanceSquared < 0
                || !Double.isFinite(interactionRange) || interactionRange < 0) {
            return false;
        }
        double allowed = interactionRange + 21.0;
        return distanceSquared <= allowed * allowed;
    }

    public void onQuit(UUID playerId) {
        blockWindows.remove(playerId);
        entityWindows.remove(playerId);
    }

    public void clear() {
        blockWindows.clear();
        entityWindows.clear();
    }

    private static final class Window {
        private long startMillis;
        private int requests;

        private Window(long startMillis) {
            this.startMillis = startMillis;
        }
    }
}
