package com.darkspirit69.jadebridge.shearable;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/** Atomically replaced, instance-scoped immutable raw block-registry ID snapshot. */
public final class ShearableState {
    private final AtomicReference<Snapshot> current =
            new AtomicReference<>(new Snapshot(List.of(), 0L, false));

    public Snapshot snapshot() {
        return current.get();
    }

    public Snapshot replace(List<Integer> rawBlockIds) {
        Objects.requireNonNull(rawBlockIds, "rawBlockIds");
        if (rawBlockIds.isEmpty() || rawBlockIds.stream().anyMatch(id -> id == null || id < 0)) {
            throw new IllegalArgumentException("A shearable snapshot requires non-negative raw block IDs");
        }
        Snapshot next;
        Snapshot previous;
        do {
            previous = current.get();
            next = new Snapshot(List.copyOf(rawBlockIds), previous.generation() + 1L, true);
        } while (!current.compareAndSet(previous, next));
        return next;
    }

    public void invalidate() {
        Snapshot previous;
        Snapshot next;
        do {
            previous = current.get();
            next = new Snapshot(List.of(), previous.generation() + 1L, false);
        } while (!current.compareAndSet(previous, next));
    }

    public record Snapshot(List<Integer> blockIds, long generation, boolean valid) {
        public Snapshot {
            blockIds = List.copyOf(blockIds);
        }
    }
}
