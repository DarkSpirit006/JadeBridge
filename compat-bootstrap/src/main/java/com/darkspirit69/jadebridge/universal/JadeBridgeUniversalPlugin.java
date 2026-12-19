package com.darkspirit69.jadebridge.universal;

import com.darkspirit69.jadebridge.compat.ArtifactConflictGuard;
import java.util.Optional;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Experimental Bukkit JavaPlugin entry point. Keep this class and its eager dependencies
 * Bukkit-only: adapter classes must be loaded only after exact platform/version/Java selection.
 */
public final class JadeBridgeUniversalPlugin extends JavaPlugin {
    private JadeAdapter adapter;
    private AdapterSelection selection;

    static String paperArtifactConflict(java.util.function.Predicate<String> installedPlugin) {
        return ArtifactConflictGuard.paperEntryRejection(installedPlugin);
    }

    @Override
    public void onEnable() {
        String artifactConflict = paperArtifactConflict(
                name -> getServer().getPluginManager().getPlugin(name) != null);
        if (artifactConflict != null) {
            getLogger().severe(artifactConflict);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        String minecraftVersion = MinecraftVersionDetector.detect(
                getServer().getBukkitVersion(), getServer().getVersion());
        String serverName = getServer().getName();
        String serverVersion = getServer().getVersion();
        int javaFeature = Runtime.version().feature();

        Optional<AdapterSelection> selected = AdapterSelector.select(
                minecraftVersion, serverName, serverVersion, javaFeature);
        if (selected.isEmpty()) {
            // Paper-lane selection is tried first and is byte-identical for every Paper cell;
            // Purpur/Folia cells resolve only through the registry-gated derivative path.
            selected = AdapterSelector.selectQualified(
                    minecraftVersion, serverName, serverVersion, javaFeature);
        }
        if (selected.isEmpty()) {
            getLogger().severe(AdapterSelector.unsupportedReason(minecraftVersion, serverName, javaFeature));
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        selection = selected.get();
        try {
            // Do not add adapter imports, Class literals, service providers, or eager scans here.
            adapter = AdapterLoader.load(selected, getClass().getClassLoader())
                    .orElseThrow(() -> new IllegalStateException("No adapter selected"));
            adapter.enable(this);
            getLogger().info("Experimental JadeBridge adapter active for Minecraft "
                    + selection.minecraftVersion() + " on " + selection.platform());
        } catch (Exception | LinkageError e) {
            JadeAdapter partiallyStarted = adapter;
            adapter = null;
            if (partiallyStarted != null) {
                try {
                    partiallyStarted.disable();
                } catch (RuntimeException cleanupFailure) {
                    e.addSuppressed(cleanupFailure);
                }
            }
            getLogger().severe("Could not load the selected JadeBridge adapter for Minecraft "
                    + minecraftVersion + ": " + rootMessage(e));
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        JadeAdapter active = adapter;
        adapter = null;
        if (active != null) {
            try {
                active.disable();
                getLogger().info("Experimental JadeBridge adapter shutdown completed.");
            } catch (RuntimeException e) {
                getLogger().severe("Experimental JadeBridge adapter shutdown failed: " + rootMessage(e));
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("jadebridge.admin")) {
            sender.sendMessage("You do not have permission to use this command.");
            return true;
        }
        if (selection == null || adapter == null) {
            sender.sendMessage("JadeBridge experimental adapter is not active.");
            return true;
        }
        if (adapter.onCommand(sender, command, label, args)) {
            return true;
        }
        sender.sendMessage("JadeBridge experimental adapter: Minecraft " + selection.minecraftVersion()
                + " / " + selection.platform());
        return true;
    }

    private static String rootMessage(Throwable throwable) {
        Throwable root = throwable;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        return message == null || message.isBlank() ? root.getClass().getSimpleName() : message;
    }
}
