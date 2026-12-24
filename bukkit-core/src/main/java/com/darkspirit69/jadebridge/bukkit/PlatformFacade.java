package com.darkspirit69.jadebridge.bukkit;

import java.util.List;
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

    /**
     * Defense-in-depth family cross-check: whether the running server exposes the class.
     * Used to confirm Spigot identities against {@code org.spigotmc.*} marker classes.
     */
    boolean serverClassPresent(String className);

    /** Holds the exact Jade plugin-message channels for the lifecycle-only activation footprint. */
    void registerJadeChannels(List<String> incomingChannels, List<String> outgoingChannels);

    /** Releases every Jade plugin-message channel held by this plugin. */
    void unregisterJadeChannels(List<String> incomingChannels, List<String> outgoingChannels);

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
