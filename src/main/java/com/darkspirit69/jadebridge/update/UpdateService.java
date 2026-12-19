package com.darkspirit69.jadebridge.update;

import com.darkspirit69.jadebridge.JadeBridge;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Paper scheduler/metadata adapter around the instance-scoped neutral update lifecycle.
 * Player callbacks retain the existing owning-region scheduler behavior.
 */
public final class UpdateService {

    private static final String ADMIN_PERMISSION = "jadebridge.admin";
    static final long UPDATE_CACHE_MILLIS = UpdateLifecycle.UPDATE_CACHE_MILLIS;
    static final long FAILURE_CACHE_MILLIS = UpdateLifecycle.FAILURE_CACHE_MILLIS;

    private final JadeBridge plugin;
    private final VersionComparator versionComparator;
    private final Supplier<String> serverMinecraftVersionSupplier;
    private final UpdateLifecycle lifecycle;

    public UpdateService(JadeBridge plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.versionComparator = new VersionComparator();
        ModrinthReleaseClient client = new ModrinthReleaseClient(plugin, versionComparator);
        this.serverMinecraftVersionSupplier = () -> Bukkit.getServer().getMinecraftVersion();
        this.lifecycle = new UpdateLifecycle(
                client::fetchLatestRelease,
                versionComparator::isValidMinecraftVersion,
                System::currentTimeMillis,
                ForkJoinPool.commonPool(),
                runnable -> Bukkit.getGlobalRegionScheduler().run(plugin, task -> {
                    if (plugin.isEnabled()) {
                        runnable.run();
                    }
                }));
    }

    UpdateService(
            ModrinthReleaseClient client,
            VersionComparator versionComparator,
            Supplier<String> serverMinecraftVersionSupplier,
            LongSupplier clock,
            Executor asyncExecutor,
            Consumer<Runnable> callbackDispatcher) {
        this.plugin = null;
        this.versionComparator = Objects.requireNonNull(versionComparator, "versionComparator");
        this.serverMinecraftVersionSupplier = Objects.requireNonNull(serverMinecraftVersionSupplier, "serverMinecraftVersionSupplier");
        Objects.requireNonNull(client, "client");
        this.lifecycle = new UpdateLifecycle(
                client::fetchLatestRelease,
                versionComparator::isValidMinecraftVersion,
                clock,
                asyncExecutor,
                callbackDispatcher);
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

    public void close() {
        lifecycle.close();
    }

    private void fetchForMinecraftVersion(String minecraftVersion, Consumer<UpdateResult> callback) {
        lifecycle.fetch(minecraftVersion, callback);
    }
}
