package com.darkspirit69.jadebridge.update;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * Instance-owned asynchronous update cache and in-flight request coalescing.
 * Server thread/region delivery is supplied by the artifact's callback dispatcher.
 */
public final class UpdateLifecycle {
    public static final long UPDATE_CACHE_MILLIS = TimeUnit.HOURS.toMillis(6);
    public static final long FAILURE_CACHE_MILLIS = TimeUnit.MINUTES.toMillis(15);

    private final Function<String, UpdateResult> fetcher;
    private final Predicate<String> supportedMinecraftVersion;
    private final LongSupplier clock;
    private final Executor asyncExecutor;
    private final Consumer<Runnable> callbackDispatcher;

    private final Map<String, CacheEntry> cacheByMinecraftVersion = new HashMap<>();
    private final Map<String, CompletableFuture<UpdateResult>> inFlightByMinecraftVersion = new HashMap<>();
    private long generation;
    private boolean closed;

    public UpdateLifecycle(
            Function<String, UpdateResult> fetcher,
            Predicate<String> supportedMinecraftVersion,
            LongSupplier clock,
            Executor asyncExecutor,
            Consumer<Runnable> callbackDispatcher) {
        this.fetcher = Objects.requireNonNull(fetcher, "fetcher");
        this.supportedMinecraftVersion = Objects.requireNonNull(
                supportedMinecraftVersion, "supportedMinecraftVersion");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.asyncExecutor = Objects.requireNonNull(asyncExecutor, "asyncExecutor");
        this.callbackDispatcher = Objects.requireNonNull(callbackDispatcher, "callbackDispatcher");
    }

    public void fetch(String minecraftVersion, Consumer<UpdateResult> callback) {
        Objects.requireNonNull(callback, "callback");
        final long requestGeneration;
        synchronized (this) {
            if (closed) {
                return;
            }
            requestGeneration = generation;
        }
        if (!supportedMinecraftVersion.test(minecraftVersion)) {
            UpdateResult unsupported = UpdateResult.unsupportedMinecraft(minecraftVersion);
            dispatch(requestGeneration, () -> callback.accept(unsupported));
            return;
        }

        CompletableFuture<UpdateResult> check;
        synchronized (this) {
            if (closed || generation != requestGeneration) {
                return;
            }
            check = cachedOrStartFetch(minecraftVersion, requestGeneration);
        }
        check.whenComplete((result, throwable) -> {
            UpdateResult delivered = resultOrFailure(minecraftVersion, result, throwable);
            dispatch(requestGeneration, () -> callback.accept(delivered));
        });
    }

    /** Caller holds this instance's monitor and has validated the request generation. */
    private CompletableFuture<UpdateResult> cachedOrStartFetch(String minecraftVersion, long requestGeneration) {
        CacheEntry cached = cacheByMinecraftVersion.get(minecraftVersion);
        if (isFresh(cached, clock.getAsLong())) {
            return CompletableFuture.completedFuture(cached.result());
        }
        CompletableFuture<UpdateResult> existing = inFlightByMinecraftVersion.get(minecraftVersion);
        if (existing != null && !existing.isDone()) {
            return existing;
        }
        return startFetch(minecraftVersion, requestGeneration);
    }

    /** Caller holds this instance's monitor. */
    private CompletableFuture<UpdateResult> startFetch(String minecraftVersion, long requestGeneration) {
        CompletableFuture<UpdateResult> started = CompletableFuture.supplyAsync(
                () -> fetcher.apply(minecraftVersion), asyncExecutor);
        inFlightByMinecraftVersion.put(minecraftVersion, started);
        started.whenComplete((result, throwable) -> recordCompletion(
                minecraftVersion, requestGeneration, started, resultOrFailure(minecraftVersion, result, throwable)));
        return started;
    }

    private void recordCompletion(String minecraftVersion, long requestGeneration,
            CompletableFuture<UpdateResult> started, UpdateResult result) {
        synchronized (this) {
            inFlightByMinecraftVersion.remove(minecraftVersion, started);
            if (!closed && generation == requestGeneration) {
                cacheByMinecraftVersion.put(minecraftVersion, new CacheEntry(result, clock.getAsLong()));
            }
        }
    }

    private void dispatch(long expectedGeneration, Runnable delivery) {
        callbackDispatcher.accept(() -> {
            synchronized (this) {
                if (closed || generation != expectedGeneration) {
                    return;
                }
            }
            delivery.run();
        });
    }

    public synchronized void clear() {
        generation++;
        cacheByMinecraftVersion.clear();
        inFlightByMinecraftVersion.clear();
    }

    public synchronized void close() {
        if (!closed) {
            closed = true;
            clear();
        }
    }

    private static boolean isFresh(CacheEntry cached, long now) {
        return cached != null && now - cached.cachedAtMillis() < cacheLifetimeMillis(cached.result());
    }

    private static UpdateResult resultOrFailure(String minecraftVersion, UpdateResult result, Throwable throwable) {
        return throwable != null || result == null ? UpdateResult.checkFailed(minecraftVersion) : result;
    }

    private static long cacheLifetimeMillis(UpdateResult result) {
        return result.hasRelease() ? UPDATE_CACHE_MILLIS : FAILURE_CACHE_MILLIS;
    }

    private record CacheEntry(UpdateResult result, long cachedAtMillis) {
    }
}
