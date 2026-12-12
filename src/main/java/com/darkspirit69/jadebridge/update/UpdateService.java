package com.darkspirit69.jadebridge.update;

import com.darkspirit69.jadebridge.JadeBridge;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Coordinates asynchronous, compatibility-aware update checks keyed by the
 * exact server Minecraft version and delivers results on the global region
 * thread; player callbacks additionally hop onto each player's own entity
 * scheduler so permission checks and messages run on the owning region thread.
 */
public final class UpdateService {

    private static final String ADMIN_PERMISSION = "jadebridge.admin";
    static final long UPDATE_CACHE_MILLIS = TimeUnit.HOURS.toMillis(6);
    static final long FAILURE_CACHE_MILLIS = TimeUnit.MINUTES.toMillis(15);

    private final JadeBridge plugin;
    private final ModrinthReleaseClient client;
    private final VersionComparator versionComparator;
    private final Supplier<String> serverMinecraftVersionSupplier;
    private final LongSupplier clock;
    private final Executor asyncExecutor;
    private final Consumer<Runnable> callbackDispatcher;

    private final Map<String, CacheEntry> cacheByMinecraftVersion = new HashMap<>();
    private final Map<String, CompletableFuture<UpdateResult>> inFlightByMinecraftVersion = new HashMap<>();

    public UpdateService(JadeBridge plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.versionComparator = new VersionComparator();
        this.client = new ModrinthReleaseClient(plugin, versionComparator);
        this.serverMinecraftVersionSupplier = () -> Bukkit.getServer().getMinecraftVersion();
        this.clock = System::currentTimeMillis;
        this.asyncExecutor = ForkJoinPool.commonPool();
        this.callbackDispatcher = runnable -> Bukkit.getGlobalRegionScheduler().run(plugin, task -> {
            if (plugin.isEnabled()) {
                runnable.run();
            }
        });
    }

    UpdateService(
            ModrinthReleaseClient client,
            VersionComparator versionComparator,
            Supplier<String> serverMinecraftVersionSupplier,
            LongSupplier clock,
            Executor asyncExecutor,
            Consumer<Runnable> callbackDispatcher) {
        this.plugin = null;
        this.client = Objects.requireNonNull(client, "client");
        this.versionComparator = Objects.requireNonNull(versionComparator, "versionComparator");
        this.serverMinecraftVersionSupplier = Objects.requireNonNull(serverMinecraftVersionSupplier, "serverMinecraftVersionSupplier");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.asyncExecutor = Objects.requireNonNull(asyncExecutor, "asyncExecutor");
        this.callbackDispatcher = Objects.requireNonNull(callbackDispatcher, "callbackDispatcher");
    }

    public void checkForPlayer(Player player, Consumer<UpdateResult> callback) {
        if (!player.hasPermission(ADMIN_PERMISSION)) {
            return;
        }
        fetchAsync(result -> player.getScheduler().run(plugin, task -> {
            if (!player.isOnline() || !player.hasPermission(ADMIN_PERMISSION)) {
                return;
            }
            callback.accept(result);
        }, null));
    }

    public void checkForSender(CommandSender sender, Consumer<UpdateResult> callback) {
        fetchAsync(result -> {
            if (sender instanceof Player player) {
                player.getScheduler().run(plugin, task -> {
                    if (!player.isOnline() || !player.hasPermission(ADMIN_PERMISSION)) {
                        return;
                    }
                    callback.accept(result);
                }, null);
            } else {
                callback.accept(result);
            }
        });
    }

    public String serverMinecraftVersion() {
        try {
            String raw = serverMinecraftVersionSupplier.get();
            return raw == null ? null : raw.trim();
        } catch (RuntimeException e) {
            return null;
        }
    }

    public boolean isNewer(String candidate, String current) {
        return versionComparator.isNewer(candidate, current);
    }

    public int countVersionsBehind(UpdateResult result, String current) {
        return versionComparator.countVersionsBehind(result.releaseVersions(), current, result.latestVersion());
    }

    void checkForMinecraftVersion(String minecraftVersion, Consumer<UpdateResult> callback) {
        fetchForMinecraftVersion(minecraftVersion, callback);
    }

    private void fetchAsync(Consumer<UpdateResult> callback) {
        fetchForMinecraftVersion(serverMinecraftVersion(), callback);
    }

    private void fetchForMinecraftVersion(String minecraftVersion, Consumer<UpdateResult> callback) {
        if (!versionComparator.isValidMinecraftVersion(minecraftVersion)) {
            UpdateResult unsupported = UpdateResult.unsupportedMinecraft(minecraftVersion);
            callbackDispatcher.accept(() -> callback.accept(unsupported));
            return;
        }

        CompletableFuture<UpdateResult> check;
        synchronized (this) {
            long now = clock.getAsLong();
            CacheEntry cached = cacheByMinecraftVersion.get(minecraftVersion);
            if (cached != null && now - cached.cachedAtMillis() < cacheLifetimeMillis(cached.result())) {
                check = CompletableFuture.completedFuture(cached.result());
            } else {
                CompletableFuture<UpdateResult> existing = inFlightByMinecraftVersion.get(minecraftVersion);
                if (existing != null && !existing.isDone()) {
                    check = existing;
                } else {
                    CompletableFuture<UpdateResult> started = CompletableFuture.supplyAsync(
                            () -> client.fetchLatestRelease(minecraftVersion),
                            asyncExecutor);
                    inFlightByMinecraftVersion.put(minecraftVersion, started);
                    started.whenComplete((result, throwable) -> {
                        UpdateResult toCache = (throwable != null || result == null)
                                ? UpdateResult.checkFailed(minecraftVersion)
                                : result;
                        synchronized (UpdateService.this) {
                            inFlightByMinecraftVersion.remove(minecraftVersion, started);
                            cacheByMinecraftVersion.put(minecraftVersion, new CacheEntry(toCache, clock.getAsLong()));
                        }
                    });
                    check = started;
                }
            }
        }

        check.whenComplete((result, throwable) -> {
            UpdateResult delivered = (throwable != null || result == null)
                    ? UpdateResult.checkFailed(minecraftVersion)
                    : result;
            callbackDispatcher.accept(() -> callback.accept(delivered));
        });
    }

    private static long cacheLifetimeMillis(UpdateResult result) {
        return result.hasRelease() ? UPDATE_CACHE_MILLIS : FAILURE_CACHE_MILLIS;
    }

    private record CacheEntry(UpdateResult result, long cachedAtMillis) {
    }
}
