package com.darkspirit69.jadebridge.legacy;

import java.util.function.BiConsumer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Shared incoming plugin-message entry for the legacy request channels: null-plugin
 * guard, channel guard, payload copy, and the main-thread hop. Each adapter supplies
 * its own block/entity handlers, which stay exact-version specific.
 */
public final class LegacyPluginMessageRouter {
    private LegacyPluginMessageRouter() {
    }

    public static void route(JavaPlugin active, String channel, String requestBlockChannel,
            String requestEntityChannel, byte[] bytes, BiConsumer<JavaPlugin, byte[]> blockHandler,
            BiConsumer<JavaPlugin, byte[]> entityHandler) {
        if (active == null || (!requestBlockChannel.equals(channel) && !requestEntityChannel.equals(channel))) {
            return;
        }
        byte[] payload = bytes.clone();
        Runnable work = requestBlockChannel.equals(channel)
                ? () -> blockHandler.accept(active, payload)
                : () -> entityHandler.accept(active, payload);
        if (Bukkit.isPrimaryThread()) {
            work.run();
        } else {
            Bukkit.getScheduler().runTask(active, work);
        }
    }
}
