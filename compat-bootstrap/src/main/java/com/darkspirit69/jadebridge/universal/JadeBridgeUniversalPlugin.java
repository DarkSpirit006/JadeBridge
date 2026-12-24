package com.darkspirit69.jadebridge.universal;

import com.darkspirit69.jadebridge.compat.ArtifactConflictGuard;
import java.util.Optional;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Bukkit JavaPlugin entry point. Keep this class and its eager dependencies
 * Bukkit-only: adapter classes must be loaded only after exact platform/version/Java selection.
 */
public final class JadeBridgeUniversalPlugin extends JavaPlugin {
    private JadeAdapter adapter;
    private AdapterSelection selection;
    private UpdateGate updateGate;
    private String updateGateUnavailableReason = "update service not discovered yet";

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
            getLogger().info("JadeBridge adapter active for Minecraft "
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
            StageLog.failure(this, "enable FAILED",
                    "adapter for Minecraft " + minecraftVersion + " could not start: "
                            + rootMessage(e), e);
            getLogger().severe("Could not load the selected JadeBridge adapter for Minecraft "
                    + minecraftVersion + ": " + rootMessage(e));
            getServer().getPluginManager().disablePlugin(this);
        }
        if (adapter != null) {
            // Stage logging and the GUI listener must never break enable: each
            // is guarded so a logging/registration failure degrades to a missing
            // line, not a disabled plugin.
            try {
                logEnableStages();
            } catch (RuntimeException | LinkageError e) {
                StageLog.failure(this, "enable FAILED", "stage logging failed (" + rootMessage(e) + ")", e);
            }
            discoverUpdateGate();
            try {
                registerStatusGuiListener();
            } catch (RuntimeException | LinkageError e) {
                StageLog.failure(this, "enable FAILED",
                        "status GUI listener registration failed (" + rootMessage(e)
                                + ") — status falls back to text", e);
            }
            StageLog.debug(this, debugEnabled(), "enable complete",
                    "JadeBridge " + getDescription().getVersion() + " active for Minecraft "
                            + selection.minecraftVersion() + " on " + selection.platform());
        }
    }

    /** Effective debug flag read at enable time (persisted config.yml {@code debug}). */
    private boolean debugEnabled() {
        return getConfig().getBoolean("debug", false);
    }

    /**
     * The enable-stage lines (C10 Part 1): one plain-word line per enable
     * stage, identical on every era, debug-gated so off stays quiet. Each
     * adapter additionally logs its own {@code enable listeners registered}
     * line (events + plugin channels) from inside {@code enable}.
     */
    private void logEnableStages() {
        boolean debug = debugEnabled();
        StageLog.debug(this, debug, "enable config loaded",
                "debug=" + debug + " (config.yml; persisted across restarts)");
        StageLog.debug(this, debug, "enable adapter selected",
                "impl=" + simpleName(selection.implementationClass())
                        + ", minecraft=" + selection.minecraftVersion()
                        + ", platform=" + selection.platform()
                        + ", java=" + Runtime.version().feature());
        StageLog.debug(this, debug, "enable command registered",
                "/jadebridge (plugin.yml command → JadeBridgeUniversalPlugin.onCommand;"
                        + " subcommands version|status|providers|reload|update|debug)");
        EraCommandBridge bridge = adapter.eraCommandBridge();
        StageLog.debug(this, debug, "enable providers",
                "block=" + bridge.blockProviderCount() + ", entity=" + bridge.entityProviderCount()
                        + " (ids: /jadebridge providers)");
        if (debug) {
            StageLog.debug(this, true, "enable build sha256", buildSha256());
        }
    }

    /** SHA-256 of this plugin's own jar, hex — the debug provenance line. */
    private String buildSha256() {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            try (java.io.InputStream in = new java.io.FileInputStream(getFile())) {
                int read;
                while ((read = in.read(buffer)) > 0) {
                    digest.update(buffer, 0, read);
                }
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) {
                hex.append(Character.forDigit((b >> 4) & 0xf, 16))
                        .append(Character.forDigit(b & 0xf, 16));
            }
            return hex.toString();
        } catch (Exception e) {
            return "unavailable (" + rootMessage(e) + ")";
        }
    }

    /**
     * Registers the ONE status-GUI listener for adapter eras (1.21.x + 26.4).
     * Payload eras (26.1.2-26.3) extract {@code JadeBridgeRuntime}, which
     * registers its own copy — two listeners would double-fire the update slot.
     */
    private void registerStatusGuiListener() {
        if (getServer().getPluginManager().getPlugin("JadeBridgeRuntime") != null) {
            return;
        }
        getServer().getPluginManager().registerEvents(new StatusGuiListener(player -> {
            UpdateGate gate = updateGate;
            if (gate != null) {
                gate.sendUpdateLink(player);
            } else {
                player.sendMessage("update check: unavailable ("
                        + (updateGateUnavailableReason == null
                                ? "no update service" : updateGateUnavailableReason) + ")");
            }
        }), this);
        StageLog.debug(this, debugEnabled(), "enable listeners registered",
                "events=[StatusGuiListener (status inventories only: click+drag cancelled,"
                        + " update slot sends the chat link, close slot closes)]");
    }

    /**
     * Discovers the update-system gate from the same artifact through
     * {@code META-INF/services}. Fails soft: a missing or broken gate only
     * changes the {@code update check: unavailable (...)} line, never enable.
     * Catches {@link Throwable} — {@code ServiceConfigurationError} (and any
     * other Error a broken provider throws) previously escaped as an uncaught
     * error AFTER "JadeBridge adapter active", disabling the plugin and
     * tearing the listeners down (C10 Part 2, F1).
     */
    private void discoverUpdateGate() {
        try {
            for (UpdateGate gate : java.util.ServiceLoader.load(
                    UpdateGate.class, getClass().getClassLoader())) {
                updateGate = gate;
                break;
            }
            if (updateGate != null) {
                updateGate.bind(this);
                updateGateUnavailableReason = null;
                StageLog.debug(this, debugEnabled(), "enable update gate",
                        "discovered and bound (META-INF/services)");
            } else {
                updateGateUnavailableReason = "update service not present in this artifact";
                StageLog.debug(this, debugEnabled(), "enable update gate",
                        "not present in this artifact (fail-soft)");
            }
        } catch (Throwable e) {
            updateGate = null;
            updateGateUnavailableReason = "update service failed to load ("
                    + rootMessage(e) + ")";
            StageLog.failure(this, "enable update gate",
                    "failed soft (" + rootMessage(e) + ") — enable continues, the command"
                            + " tree reports update check: unavailable", e);
            getLogger().fine("Update gate unavailable: " + rootMessage(e));
        }
    }

    @Override
    public void onDisable() {
        UpdateGate gate = updateGate;
        updateGate = null;
        if (gate != null) {
            try {
                gate.close();
            } catch (RuntimeException e) {
                getLogger().fine("Update gate close failed: " + rootMessage(e));
            }
        }
        JadeAdapter active = adapter;
        adapter = null;
        if (active != null) {
            try {
                active.disable();
                getLogger().info("JadeBridge adapter shutdown completed.");
            } catch (RuntimeException e) {
                getLogger().severe("JadeBridge adapter shutdown failed: " + rootMessage(e));
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!"jadebridge".equalsIgnoreCase(command.getName())) {
            return false;
        }
        if (!sender.hasPermission("jadebridge.admin")) {
            sender.sendMessage("You do not have permission to use this command.");
            return true;
        }
        if (selection == null || adapter == null) {
            sender.sendMessage("JadeBridge adapter is not active.");
            return true;
        }
        String subcommand = args.length == 0 ? "status" : args[0].toLowerCase(java.util.Locale.ROOT);
        if ("version".equals(subcommand)) {
            sendVersion(sender);
            return true;
        }
        // Payload eras (26.1.2-26.3) keep their existing full command tree
        // through the target plugin's onCommand; it answers every subcommand.
        if (adapter.onCommand(sender, command, label, args)) {
            return true;
        }
        EraCommandBridge bridge = adapter.eraCommandBridge();
        dispatchEraCommand(sender, bridge, subcommand, args);
        return true;
    }

    /**
     * The era-routed subcommand switch (extracted from {@link #onCommand};
     * behaviour unchanged).
     */
    private void dispatchEraCommand(CommandSender sender, EraCommandBridge bridge,
            String subcommand, String[] args) {
        switch (subcommand) {
            case "status" -> sendStatus(sender, bridge);
            case "providers" -> sendProviders(sender, bridge);
            case "reload" -> {
                if (bridge.reload()) {
                    sender.sendMessage("JadeBridge configuration reloaded.");
                } else {
                    sender.sendMessage("reload not available on this era ("
                            + bridge.eraLabel() + " exposes no reloadable settings)");
                }
            }
            case "update" -> {
                if (updateGate != null) {
                    updateGate.checkNow(sender);
                } else {
                    sender.sendMessage("update check: unavailable ("
                            + (updateGateUnavailableReason == null
                                    ? "no update service" : updateGateUnavailableReason) + ")");
                }
            }
            case "debug" -> handleDebug(sender, bridge, args);
            default -> sender.sendMessage(
                    "Usage: /jadebridge <version|status|providers|reload|update|debug [on|off]>");
        }
    }

    @Override
    public java.util.List<String> onTabComplete(CommandSender sender, Command command,
            String alias, String[] args) {
        if (!sender.hasPermission("jadebridge.admin")) {
            return java.util.List.of();
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(java.util.Locale.ROOT);
            java.util.List<String> subcommands =
                    java.util.List.of("version", "status", "providers", "reload", "update", "debug");
            java.util.List<String> matches = new java.util.ArrayList<>();
            for (String sub : subcommands) {
                if (sub.startsWith(prefix)) {
                    matches.add(sub);
                }
            }
            return matches;
        }
        if (args.length == 2 && "debug".equalsIgnoreCase(args[0])) {
            String prefix = args[1].toLowerCase(java.util.Locale.ROOT);
            java.util.List<String> matches = new java.util.ArrayList<>();
            for (String state : java.util.List.of("on", "off")) {
                if (state.startsWith(prefix)) {
                    matches.add(state);
                }
            }
            return matches;
        }
        return java.util.List.of();
    }

    private void sendVersion(CommandSender sender) {
        sender.sendMessage("JadeBridge " + getDescription().getVersion()
                + " (Minecraft " + selection.minecraftVersion() + " / " + selection.platform() + ")");
        if (updateGate != null) {
            updateGate.checkNow(sender);
        } else {
            sender.sendMessage("update check: unavailable ("
                    + (updateGateUnavailableReason == null
                            ? "no update service" : updateGateUnavailableReason) + ")");
        }
    }

    private void sendStatus(CommandSender sender, EraCommandBridge bridge) {
        StatusModel model = buildStatusModel(bridge);
        if (sender instanceof org.bukkit.entity.Player player) {
            if (bridge.openStatusGui(player, model)) {
                sender.sendMessage(model.headline());
                return;
            }
            // No GUI opener on this era: honest text fallback for players too.
        }
        for (String line : model.consoleLines()) {
            sender.sendMessage(line);
        }
    }

    private void sendProviders(CommandSender sender, EraCommandBridge bridge) {
        java.util.List<String> blocks = bridge.blockProviderIds();
        java.util.List<String> entities = bridge.entityProviderIds();
        if (blocks == null && entities == null) {
            sender.sendMessage("provider lists not tracked on this era ("
                    + bridge.eraLabel() + "); see /jadebridge status");
            return;
        }
        sender.sendMessage("Block providers: " + (blocks == null ? "not tracked"
                : String.join(", ", blocks)));
        sender.sendMessage("Entity providers: " + (entities == null ? "not tracked"
                : String.join(", ", entities)));
    }

    private void handleDebug(CommandSender sender, EraCommandBridge bridge, String[] args) {
        String state = bridge.debugState();
        if (state == null) {
            sender.sendMessage("debug flag not tracked on this era ("
                    + bridge.eraLabel() + " exposes no debug setting)");
            return;
        }
        if (args.length == 2 && (args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("off"))) {
            if (!bridge.setDebug(args[1].equalsIgnoreCase("on"))) {
                sender.sendMessage("debug flag not writable on this era (" + bridge.eraLabel() + ")");
                return;
            }
            state = args[1].equalsIgnoreCase("on") ? "on" : "off";
        }
        sender.sendMessage("JadeBridge debug logging is " + state
                + ". Use /jadebridge debug <on|off>.");
    }

    /** Assembles the headless status model from universal facts, era bridge data, and the registry. */
    StatusModel buildStatusModel(EraCommandBridge bridge) {
        StatusModel.EvidenceSplit split = StatusModel.evidenceSplit(
                runtimeFamily(selection.platform()), selection.minecraftVersion());
        String artifactName = null;
        try {
            artifactName = getFile().getName();
        } catch (RuntimeException | LinkageError ignored) {
            // Descriptor without a file handle: the model falls back honestly.
        }
        return new StatusModel(
                getName(),
                getDescription().getVersion(),
                artifactName,
                selection.platform().name(),
                selection.minecraftVersion(),
                simpleName(selection.implementationClass()),
                bridge.eraLabel(),
                updateGate != null ? updateGate.stateLine()
                        : "unavailable (" + (updateGateUnavailableReason == null
                                ? "no update service" : updateGateUnavailableReason) + ")",
                bridge.activeSessions(),
                bridge.blockProviderIds(),
                bridge.blockProviderCount(),
                bridge.entityProviderIds(),
                bridge.entityProviderCount(),
                bridge.debugState(),
                java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime(),
                split.works(),
                split.doesNotWork());
    }

    private static String simpleName(String className) {
        int dot = className.lastIndexOf('.');
        return dot < 0 ? className : className.substring(dot + 1);
    }

    private static com.darkspirit69.jadebridge.compat.RuntimePlatform runtimeFamily(
            ServerPlatform platform) {
        switch (platform) {
            case PAPER:
                return com.darkspirit69.jadebridge.compat.RuntimePlatform.PAPER;
            case PURPUR:
                return com.darkspirit69.jadebridge.compat.RuntimePlatform.PURPUR;
            case FOLIA:
                return com.darkspirit69.jadebridge.compat.RuntimePlatform.FOLIA;
            case SPIGOT:
                return com.darkspirit69.jadebridge.compat.RuntimePlatform.SPIGOT;
            case CRAFTBUKKIT:
                return com.darkspirit69.jadebridge.compat.RuntimePlatform.CRAFTBUKKIT;
            default:
                return com.darkspirit69.jadebridge.compat.RuntimePlatform.UNKNOWN;
        }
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
