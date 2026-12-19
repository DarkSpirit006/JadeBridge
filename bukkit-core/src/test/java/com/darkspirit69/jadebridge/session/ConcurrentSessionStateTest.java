package com.darkspirit69.jadebridge.session;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ConcurrentSessionStateTest {

    private static final int THREADS = 8;
    private static final int PER_THREAD = 10_000;

    @Test
    void countersLoseNoUpdatesUnderConcurrentIncrements() throws Exception {
        SessionManager sessions = new SessionManager();
        runConcurrently(() -> {
            for (int i = 0; i < PER_THREAD; i++) {
                sessions.countBlockRequest();
                sessions.countEntityRequest();
                sessions.countRejected();
            }
        });
        long expected = (long) THREADS * PER_THREAD;
        assertEquals(expected, sessions.totalBlockRequests());
        assertEquals(expected, sessions.totalEntityRequests());
        assertEquals(expected, sessions.rejectedRequests());
    }

    @Test
    void clearCountersResetsEveryCounter() throws Exception {
        SessionManager sessions = new SessionManager();
        runConcurrently(() -> {
            for (int i = 0; i < PER_THREAD; i++) {
                sessions.countBlockRequest();
                sessions.countEntityRequest();
                sessions.countRejected();
            }
        });
        sessions.clearCounters();
        assertEquals(0, sessions.totalBlockRequests());
        assertEquals(0, sessions.totalEntityRequests());
        assertEquals(0, sessions.rejectedRequests());
    }

    @Test
    void rateLimiterNeverOverGrantsWithinOneWindow() throws Exception {
        RateLimiter limiter = new RateLimiter(20);
        AtomicInteger granted = new AtomicInteger();
        runConcurrently(() -> {
            for (int i = 0; i < PER_THREAD; i++) {
                if (limiter.tryAcquire(1_000L)) {
                    granted.incrementAndGet();
                }
            }
        });
        assertEquals(20, granted.get());
    }

    private static void runConcurrently(Runnable body) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        try {
            CountDownLatch start = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(THREADS);
            final Throwable[] failure = new Throwable[1];
            for (int t = 0; t < THREADS; t++) {
                pool.execute(() -> {
                    try {
                        start.await();
                        body.run();
                    } catch (Throwable e) {
                        failure[0] = e;
                    } finally {
                        done.countDown();
                    }
                });
            }
            start.countDown();
            if (!done.await(60, TimeUnit.SECONDS)) {
                throw new AssertionError("concurrent test body did not finish within 60s");
            }
            if (failure[0] != null) {
                throw new AssertionError("concurrent test body failed", failure[0]);
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
