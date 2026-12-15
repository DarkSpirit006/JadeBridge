package com.darkspirit69.jadebridge.update;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class UpdateLifecycleTest {
    @Test
    void coalescesInFlightChecksCachesPerInstanceAndRejectsInvalidCoordinates() {
        AtomicInteger fetches = new AtomicInteger();
        AtomicLong now = new AtomicLong(1_000L);
        List<Runnable> async = new ArrayList<>();
        List<UpdateResult> delivered = new ArrayList<>();
        UpdateLifecycle lifecycle = new UpdateLifecycle(
                version -> {
                    fetches.incrementAndGet();
                    return UpdateResult.noCompatibleRelease(version);
                },
                "1.21.11"::equals,
                now::get,
                async::add,
                Runnable::run);

        lifecycle.fetch("1.21.11", delivered::add);
        lifecycle.fetch("1.21.11", delivered::add);
        assertEquals(1, async.size());
        async.remove(0).run();
        assertEquals(2, delivered.size());
        assertEquals(1, fetches.get());

        lifecycle.fetch("1.21.11", delivered::add);
        assertEquals(1, fetches.get());
        now.addAndGet(UpdateLifecycle.FAILURE_CACHE_MILLIS + 1);
        lifecycle.fetch("1.21.11", delivered::add);
        assertEquals(1, async.size());
        async.remove(0).run();
        assertEquals(2, fetches.get());

        lifecycle.fetch("paper", delivered::add);
        assertEquals(UpdateResult.Status.UNSUPPORTED_MINECRAFT,
                delivered.get(delivered.size() - 1).status());

        UpdateLifecycle separate = new UpdateLifecycle(
                version -> UpdateResult.noCompatibleRelease(version),
                "1.21.11"::equals,
                now::get,
                Runnable::run,
                Runnable::run);
        List<UpdateResult> separateResult = new ArrayList<>();
        separate.fetch("1.21.11", separateResult::add);
        assertEquals(1, separateResult.size());
        assertEquals(2, fetches.get(), "a second lifecycle must not share the first instance's cache");
    }

    @Test
    void closeDropsLateCompletionAndPreventsFurtherWork() {
        List<Runnable> async = new ArrayList<>();
        List<UpdateResult> delivered = new ArrayList<>();
        UpdateLifecycle lifecycle = new UpdateLifecycle(
                UpdateResult::noCompatibleRelease,
                "1.21.11"::equals,
                () -> 1_000L,
                async::add,
                Runnable::run);
        lifecycle.fetch("1.21.11", delivered::add);
        assertEquals(1, async.size());
        lifecycle.close();
        async.remove(0).run();
        lifecycle.fetch("1.21.11", delivered::add);
        assertEquals(0, delivered.size());
        assertEquals(0, async.size());
    }
}
