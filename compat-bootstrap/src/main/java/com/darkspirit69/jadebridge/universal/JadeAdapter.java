package com.darkspirit69.jadebridge.universal;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/** Cross-version lifecycle contract. Implementations are loaded by name only after selection. */
public interface JadeAdapter {
    void enable(JavaPlugin plugin) throws Exception;

    void disable();

    /** Optional command delegation for target payloads running behind the outer Bukkit bootstrap. */
    default boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return false;
    }
}
