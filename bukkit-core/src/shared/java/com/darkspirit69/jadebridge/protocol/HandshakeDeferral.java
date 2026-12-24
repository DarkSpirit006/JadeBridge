package com.darkspirit69.jadebridge.protocol;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-plugin-instance deferred server-handshake bodies, keyed by player UUID.
 * Payloads are copied at the boundary so callers cannot mutate a queued reply.
 */
public final class HandshakeDeferral {
    private final Map<UUID, byte[]> pendingReplies = new ConcurrentHashMap<>();

    public void defer(UUID playerId, byte[] body) {
        pendingReplies.put(Objects.requireNonNull(playerId, "playerId"),
                Objects.requireNonNull(body, "body").clone());
    }

    /** Removes and returns the queued body, or {@code null} when no reply is waiting. */
    public byte[] poll(UUID playerId) {
        return pendingReplies.remove(playerId);
    }

    public void discard(UUID playerId) {
        pendingReplies.remove(playerId);
    }

    public int pendingCount() {
        return pendingReplies.size();
    }

    public void clear() {
        pendingReplies.clear();
    }
}
