package com.darkspirit69.jadebridge.bukkit;

/** Raw Bukkit metadata; no Paper-only Server#getMinecraftVersion() is used. */
public record ServerIdentity(String serverName, String serverVersion, String bukkitVersion) {
}
