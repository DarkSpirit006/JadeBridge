package com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Shared, deterministic admission/reach policy used by the Paper listener and tests. */
public final class LegacyRequestPolicy {
    public static final int MAX_PACKET_BYTES = 32 * 1024;
    public static final int REQUESTS_PER_SECOND = 20;
    private final Map<UUID, Window> windows = new ConcurrentHashMap<>();

    public boolean admit(UUID playerId, int payloadBytes, boolean handshaken,
                         boolean receiveChannelRegistered, long nowMillis) {
        if (payloadBytes <= 0 || payloadBytes > MAX_PACKET_BYTES || !handshaken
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
        if (!chunkLoaded || !Double.isFinite(distanceSquared) || distanceSquared < 0
                || !Double.isFinite(interactionRange) || interactionRange < 0) {
            return false;
        }
        double allowed = interactionRange + 21.0;
        return distanceSquared <= allowed * allowed;
    }

    public void onQuit(UUID playerId) {
        windows.remove(playerId);
    }

    public void clear() {
        windows.clear();
    }

    private static final class Window {
        private long startMillis;
        private int requests;

        private Window(long startMillis) {
            this.startMillis = startMillis;
        }
    }
}
