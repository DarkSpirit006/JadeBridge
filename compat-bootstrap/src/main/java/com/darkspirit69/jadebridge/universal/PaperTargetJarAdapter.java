package com.darkspirit69.jadebridge.universal;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Starts an exact, separately compiled Paper target payload embedded as a nested plugin JAR.
 * The payload is extracted only after the bootstrap has selected its exact Minecraft version
 * and Java floor, so classes from other target/JVM lines are never scanned or loaded.
 */
public final class PaperTargetJarAdapter implements JadeAdapter {
    private static final Map<String, String> PAYLOADS = Map.of(
            "26.1.2", "META-INF/jadebridge/payloads/mc26_1_2.jar",
            "26.2", "META-INF/jadebridge/payloads/mc26_2.jar",
            "26.3", "META-INF/jadebridge/payloads/mc26_3.jar");
    private Plugin targetPlugin;
    private JavaPlugin bootstrap;

    @Override
    public void enable(JavaPlugin plugin) throws Exception {
        String minecraftVersion = MinecraftVersionDetector.detect(
                plugin.getServer().getBukkitVersion(), plugin.getServer().getVersion());
        String resource = PAYLOADS.get(minecraftVersion);
        if (resource == null) {
            throw new IllegalStateException("No embedded Paper target payload for Minecraft " + minecraftVersion);
        }
        if (Runtime.version().feature() < 25) {
            throw new IllegalStateException("Paper " + minecraftVersion + " payload requires Java 25 or newer");
        }
        this.bootstrap = plugin;

        Path payloadDirectory = Files.createTempDirectory("jadebridge-runtime-");
        Path payloadJar = payloadDirectory.resolve("JadeBridgeRuntime-" + minecraftVersion + ".jar");
        try (InputStream input = plugin.getResource(resource)) {
            if (input == null) {
                throw new IOException("Missing embedded target payload " + resource);
            }
            Path staging = Files.createTempFile(payloadDirectory, "target-", ".jar.tmp");
            try {
                Files.copy(input, staging, StandardCopyOption.REPLACE_EXISTING);
                if (Files.size(staging) < 1) {
                    throw new IOException("Embedded target payload is empty: " + resource);
                }
                try {
                    Files.move(staging, payloadJar, StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException atomicMoveUnavailable) {
                    Files.move(staging, payloadJar, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(staging);
            }
        }

        PluginManager manager = Bukkit.getPluginManager();
        Plugin existing = manager.getPlugin("JadeBridgeRuntime");
        if (existing == null) {
            existing = manager.loadPlugin(payloadJar.toFile());
        } else if (!existing.getDescription().getVersion().equals(plugin.getDescription().getVersion())
                || !"com.darkspirit69.jadebridge.JadeBridge".equals(existing.getDescription().getMain())) {
            throw new IllegalStateException("A different JadeBridgeRuntime payload is already loaded");
        }
        if (existing == null) {
            throw new IllegalStateException("Paper returned no plugin for the embedded runtime payload");
        }
        if (!existing.isEnabled()) {
            manager.enablePlugin(existing);
        }
        if (!existing.isEnabled()) {
            throw new IllegalStateException("Paper did not enable the embedded JadeBridge runtime payload");
        }
        targetPlugin = existing;
        plugin.getLogger().info("Paper " + minecraftVersion + " target payload enabled through its isolated plugin classloader.");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Plugin target = targetPlugin;
        return target instanceof JavaPlugin javaPlugin && javaPlugin.onCommand(sender, command, label, args);
    }

    @Override
    public void disable() {
        Plugin target = targetPlugin;
        targetPlugin = null;
        JavaPlugin host = bootstrap;
        bootstrap = null;
        if (target != null && target.isEnabled()) {
            Bukkit.getPluginManager().disablePlugin(target);
        }
        if (target != null && host != null) {
            host.getLogger().info("Embedded JadeBridge target payload shutdown completed.");
        }
    }
}
