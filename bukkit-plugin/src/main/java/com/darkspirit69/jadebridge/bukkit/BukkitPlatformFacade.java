package com.darkspirit69.jadebridge.bukkit;

import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/** Oldest-common-Bukkit implementation; intentionally uses neither Paper metadata nor Adventure/SLF4J. */
public final class BukkitPlatformFacade implements PlatformFacade {
    private final JavaPlugin plugin;

    public BukkitPlatformFacade(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    @Override
    public String serverName() {
        return plugin.getServer().getName();
    }

    @Override
    public String serverVersion() {
        return plugin.getServer().getVersion();
    }

    @Override
    public String bukkitVersion() {
        return plugin.getServer().getBukkitVersion();
    }

    @Override
    public String pluginVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public Logger logger() {
        return plugin.getLogger();
    }

    @Override
    public boolean isPluginInstalled(String pluginName) {
        return plugin.getServer().getPluginManager().getPlugin(pluginName) != null;
    }

    @Override
    public void disableSelf() {
        plugin.getServer().getPluginManager().disablePlugin(plugin);
    }

    @Override
    public boolean isPrimaryThread() {
        return Bukkit.isPrimaryThread();
    }

    @Override
    public void runSync(Runnable task) {
        plugin.getServer().getScheduler().runTask(plugin, task);
    }

    @Override
    public void runAsync(Runnable task) {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, task);
    }

    @Override
    public boolean hasPermission(CommandSender sender, String permission) {
        return sender.hasPermission(permission);
    }

    @Override
    public void sendPlain(CommandSender sender, String message) {
        sender.sendMessage(message);
    }
}
