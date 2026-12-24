package com.darkspirit69.jadebridge.legacy;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Shared incoming plugin-message entry for the legacy request channels: null-plugin
 * guard, channel guard, payload copy, and caller-provided dispatch. Each adapter
 * supplies its own block/entity handlers and its own region-safe executor hop, because
 * {@code Bukkit.getScheduler().runTask} throws {@link UnsupportedOperationException}
 * on Folia (region threading disables {@code CraftScheduler.handle}) and the Bukkit
 * primary-thread check does not identify the player's owning region.
 */
public final class LegacyPluginMessageRouter {
    private LegacyPluginMessageRouter() {
    }

    public static void route(JavaPlugin active, String channel, String requestBlockChannel,
            String requestEntityChannel, byte[] bytes, Consumer<Runnable> executor,
            BiConsumer<JavaPlugin, byte[]> blockHandler,
            BiConsumer<JavaPlugin, byte[]> entityHandler) {
        if (active == null || (!requestBlockChannel.equals(channel) && !requestEntityChannel.equals(channel))) {
            return;
        }
        byte[] payload = bytes.clone();
        Runnable work = requestBlockChannel.equals(channel)
                ? () -> blockHandler.accept(active, payload)
                : () -> entityHandler.accept(active, payload);
        executor.accept(work);
    }
}
