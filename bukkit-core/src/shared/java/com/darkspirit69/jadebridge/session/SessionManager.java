package com.darkspirit69.jadebridge.session;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Instance-scoped Jade sessions and counters. Bukkit/Paper quit events are adapted
 * to UUID removal by the owning artifact; this class has no server API linkage.
 */
public final class SessionManager {
    private final Map<UUID, JadeSession> sessions = new ConcurrentHashMap<>();
    private final LongAdder totalBlockRequests = new LongAdder();
    private final LongAdder totalEntityRequests = new LongAdder();
    private final LongAdder rejectedRequests = new LongAdder();

    /**
     * Creates or replaces the session for a player that just finished a Jade handshake.
     * Limits are read at establishment time so a config reload applies to new sessions.
     */
    public JadeSession establish(UUID playerId, String protocolVersion, SessionSettings settings) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(protocolVersion, "protocolVersion");
        Objects.requireNonNull(settings, "settings");
        JadeSession session = new JadeSession(
                playerId,
                protocolVersion,
                new RateLimiter(settings.blockRequestLimit()),
                new RateLimiter(settings.entityRequestLimit()));
        sessions.put(playerId, session);
        return session;
    }

    public JadeSession get(UUID playerId) {
        return sessions.get(playerId);
    }

    public boolean isJadeClient(UUID playerId) {
        return sessions.containsKey(playerId);
    }

    public void remove(UUID playerId) {
        sessions.remove(playerId);
    }

    public void countBlockRequest() {
        totalBlockRequests.increment();
    }

    public void countEntityRequest() {
        totalEntityRequests.increment();
    }

    public void countRejected() {
        rejectedRequests.increment();
    }

    public int activeSessions() {
        return sessions.size();
    }

    public long totalBlockRequests() {
        return totalBlockRequests.sum();
    }

    public long totalEntityRequests() {
        return totalEntityRequests.sum();
    }

    public long rejectedRequests() {
        return rejectedRequests.sum();
    }

    public void clearCounters() {
        totalBlockRequests.reset();
        totalEntityRequests.reset();
        rejectedRequests.reset();
    }

    /** Drops active handshake state and counters during plugin shutdown/reload. */
    public void clear() {
        sessions.clear();
        clearCounters();
    }
}
