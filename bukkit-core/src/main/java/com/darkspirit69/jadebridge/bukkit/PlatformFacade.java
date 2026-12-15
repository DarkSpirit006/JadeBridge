package com.darkspirit69.jadebridge.bukkit;

import java.util.logging.Logger;
import org.bukkit.command.CommandSender;

/** Sole Bukkit API seam for the outer skeleton: metadata, JUL, scheduler, and plain commands. */
public interface PlatformFacade {
    String serverName();

    String serverVersion();

    String bukkitVersion();

    String pluginVersion();

    Logger logger();

    boolean isPluginInstalled(String pluginName);

    void disableSelf();

    boolean isPrimaryThread();

    default void requirePrimaryThread() {
        if (!isPrimaryThread()) {
            throw new IllegalStateException("This operation requires the primary Bukkit server thread");
        }
    }

    void runSync(Runnable task);

    void runAsync(Runnable task);

    boolean hasPermission(CommandSender sender, String permission);

    void sendPlain(CommandSender sender, String message);
}
