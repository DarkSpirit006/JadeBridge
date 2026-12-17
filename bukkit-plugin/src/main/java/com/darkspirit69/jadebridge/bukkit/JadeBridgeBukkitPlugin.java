package com.darkspirit69.jadebridge.bukkit;


import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Bukkit-family skeleton entry point. It reads Bukkit/JDK identity, denies every
 * unqualified coordinate in the default-denied selector, and for the exactly registered
 * coordinates performs lifecycle-only activation that registers no providers and claims
 * no Jade-client behavior.
 */
public final class JadeBridgeBukkitPlugin extends JavaPlugin {
    private PlatformFacade facade;
    private BukkitBootstrap bootstrap;

    @Override
    public void onEnable() {
        facade = new BukkitPlatformFacade(this);
        bootstrap = new BukkitBootstrap(facade);
        bootstrap.enable(Runtime.version().feature());
    }

    @Override
    public void onDisable() {
        BukkitBootstrap active = bootstrap;
        if (active != null) {
            active.deactivate();
        }
        bootstrap = null;
        facade = null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!"jadebridge".equalsIgnoreCase(command.getName())) {
            return false;
        }
        BukkitBootstrap active = bootstrap;
        if (active != null) {
            return active.onCommand(sender, args);
        }
        sender.sendMessage("JadeBridgeBukkit is not active.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        BukkitBootstrap active = bootstrap;
        return active == null ? List.of() : active.tabComplete(sender, args);
    }
}
