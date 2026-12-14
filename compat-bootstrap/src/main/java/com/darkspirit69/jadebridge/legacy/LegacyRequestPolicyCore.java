package com.darkspirit69.jadebridge.legacy;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** JDK-only admission and reach policy shared by the experimental 1.21 protocol adapters. */
public final class LegacyRequestPolicyCore {
    public static final int MAX_PACKET_BYTES = 32 * 1024;
    public static final int REQUESTS_PER_SECOND = 20;

    private final Map<UUID, Window> blockWindows = new ConcurrentHashMap<>();
    private final Map<UUID, Window> entityWindows = new ConcurrentHashMap<>();

    public boolean admitBlock(UUID playerId, int payloadBytes, boolean handshaken,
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

    public static boolean canReadBlock(double distanceSquared, double interactionRange, boolean chunkLoaded) {
        return withinReach(distanceSquared, interactionRange) && chunkLoaded;
    }

    public static boolean canReadEntity(double distanceSquared, double interactionRange,
                                        boolean entityLoaded, boolean entityRemoved, boolean targetable) {
        return entityLoaded && !entityRemoved && targetable && withinReach(distanceSquared, interactionRange);
    }

    public static boolean isTargetVisible(boolean removed, boolean spectator, boolean ridingPlayer,
                                          boolean unpickableDragon, boolean invisible,
                                          boolean living, boolean hasArmor) {
        if (removed || spectator || ridingPlayer || unpickableDragon) {
            return false;
        }
        return !invisible || (living && hasArmor);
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
