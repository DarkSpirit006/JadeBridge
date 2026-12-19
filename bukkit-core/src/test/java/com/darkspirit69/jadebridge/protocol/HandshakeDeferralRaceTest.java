package com.darkspirit69.jadebridge.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Off-server race coverage for the deferred-reply map that backs the
 * disconnect-during-scheduled-response hunt: a quit racing a channel-register flush
 * must never surface a queued reply twice, leak a pending entry, or corrupt the map.
 */
class HandshakeDeferralRaceTest {
    @Test
    void concurrentFlushAndQuitNeverDoubleSendOrLeak() throws Exception {
        HandshakeDeferral deferral = new HandshakeDeferral();
        int players = 512;
        UUID[] ids = new UUID[players];
        for (int i = 0; i < players; i++) {
            ids[i] = UUID.randomUUID();
            deferral.defer(ids[i], new byte[] {(byte) i});
        }

        java.util.Map<UUID, AtomicInteger> observations = new java.util.concurrent.ConcurrentHashMap<>();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
            for (UUID id : ids) {
                // Two racing flushers plus a quit-side discard for the SAME key: the map
                // must never hand the queued body to more than one observer.
                futures.add(pool.submit(() -> {
                    start.await();
                    if (deferral.poll(id) != null) {
                        observations.computeIfAbsent(id, ignored -> new AtomicInteger())
                                .incrementAndGet();
                    }
                    return null;
                }));
                futures.add(pool.submit(() -> {
                    start.await();
                    if (deferral.poll(id) != null) {
                        observations.computeIfAbsent(id, ignored -> new AtomicInteger())
                                .incrementAndGet();
                    }
                    return null;
                }));
                futures.add(pool.submit(() -> {
                    start.await();
                    deferral.discard(id);
                    return null;
                }));
            }
            start.countDown();
            for (java.util.concurrent.Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        for (UUID id : ids) {
            AtomicInteger seen = observations.get(id);
            assertTrue(seen == null || seen.get() <= 1,
                    "queued reply for " + id + " observed more than once");
        }
        for (UUID id : ids) {
            assertNull(deferral.poll(id), "no pending reply may leak after flush/quit races: " + id);
        }
        assertEquals(0, deferral.pendingCount());
    }

    @Test
    void clearDuringConcurrentTrafficLeavesAMapThatStillWorks() throws Exception {
        HandshakeDeferral deferral = new HandshakeDeferral();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
            for (int worker = 0; worker < 4; worker++) {
                final int index = worker;
                futures.add(pool.submit(() -> {
                    start.await();
                    for (int i = 0; i < 2_000; i++) {
                        UUID id = new UUID(index, i);
                        deferral.defer(id, new byte[] {1});
                        if ((i & 1) == 0) {
                            deferral.poll(id);
                        } else {
                            deferral.discard(id);
                        }
                        if (i % 256 == 0) {
                            deferral.clear();
                        }
                    }
                    return null;
                }));
            }
            start.countDown();
            for (java.util.concurrent.Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        deferral.clear();
        assertEquals(0, deferral.pendingCount());
        UUID probe = UUID.randomUUID();
        assertNull(deferral.poll(probe));
        deferral.defer(probe, new byte[] {9});
        assertTrue(deferral.pendingCount() == 1);
        assertEquals(9, deferral.poll(probe)[0]);
    }
}
