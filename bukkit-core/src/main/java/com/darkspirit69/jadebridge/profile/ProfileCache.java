package com.darkspirit69.jadebridge.profile;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Bounded instance-scoped profile cache with per-fetch tokens that reject stale async completions. */
public final class ProfileCache {
    public static final String DUMMY_NAME = "???";
    public static final int MAX_CACHED_PROFILES = 4_096;
    public static final int MAX_IN_FLIGHT = 256;

    private final LinkedHashMap<UUID, String> cached = new LinkedHashMap<>(64, 0.75f, true);
    private final Map<UUID, Long> inFlight = new HashMap<>();
    private long nextToken = 1L;
    private boolean closed;

    public synchronized String get(UUID uuid) {
        return uuid == null ? null : cached.get(uuid);
    }

    public synchronized void store(UUID uuid, String name) {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(name, "name");
        if (closed) {
            return;
        }
        cached.put(uuid, name);
        while (cached.size() > MAX_CACHED_PROFILES) {
            cached.remove(cached.keySet().iterator().next());
        }
    }

    /** Returns a non-zero completion token, or zero when cached/already fetching/bounded/closed. */
    public synchronized long beginFetch(UUID uuid) {
        Objects.requireNonNull(uuid, "uuid");
        if (closed || cached.containsKey(uuid) || inFlight.containsKey(uuid)
                || inFlight.size() >= MAX_IN_FLIGHT) {
            return 0L;
        }
        long token = nextToken++;
        if (nextToken <= 0L) {
            nextToken = 1L;
        }
        inFlight.put(uuid, token);
        return token;
    }

    /** A null name completes with Jade's {@code ???}; stale/discarded/closed tokens are ignored. */
    public synchronized void completeFetch(UUID uuid, long token, String name) {
        if (token == 0L || closed || !inFlight.remove(uuid, token)) {
            return;
        }
        store(uuid, name == null ? DUMMY_NAME : name);
    }

    public synchronized void discard(UUID uuid) {
        if (uuid != null) {
            cached.remove(uuid);
            inFlight.remove(uuid);
        }
    }

    public synchronized void close() {
        closed = true;
        cached.clear();
        inFlight.clear();
    }

    public synchronized int cachedCount() {
        return cached.size();
    }

    public synchronized int inFlightCount() {
        return inFlight.size();
    }
}
