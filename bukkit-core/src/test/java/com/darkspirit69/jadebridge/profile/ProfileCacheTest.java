package com.darkspirit69.jadebridge.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProfileCacheTest {
    @Test
    void coalescesFetchesCachesDummyAndRejectsStaleCompletions() {
        UUID uuid = UUID.randomUUID();
        ProfileCache cache = new ProfileCache();
        long token = cache.beginFetch(uuid);
        assertEquals(0L, cache.beginFetch(uuid));
        cache.completeFetch(uuid, token, "Alex");
        assertEquals("Alex", cache.get(uuid));
        assertEquals(0L, cache.beginFetch(uuid));

        UUID unknown = UUID.randomUUID();
        long missing = cache.beginFetch(unknown);
        cache.completeFetch(unknown, missing, null);
        assertEquals(ProfileCache.DUMMY_NAME, cache.get(unknown));

        UUID reconnecting = UUID.randomUUID();
        long stale = cache.beginFetch(reconnecting);
        cache.discard(reconnecting);
        long current = cache.beginFetch(reconnecting);
        cache.completeFetch(reconnecting, stale, "stale");
        assertNull(cache.get(reconnecting));
        cache.completeFetch(reconnecting, current, "current");
        assertEquals("current", cache.get(reconnecting));
    }

    @Test
    void boundsInFlightAndCloseInvalidatesEveryOutstandingToken() {
        ProfileCache cache = new ProfileCache();
        for (int i = 0; i < ProfileCache.MAX_IN_FLIGHT; i++) {
            long token = cache.beginFetch(UUID.randomUUID());
            org.junit.jupiter.api.Assertions.assertNotEquals(0L, token);
        }
        assertEquals(0L, cache.beginFetch(UUID.randomUUID()));
        UUID pending = UUID.randomUUID();
        ProfileCache closing = new ProfileCache();
        long token = closing.beginFetch(pending);
        closing.close();
        closing.completeFetch(pending, token, "too-late");
        closing.store(pending, "too-late");
        assertNull(closing.get(pending));
        assertEquals(0L, closing.beginFetch(UUID.randomUUID()));
    }
}
