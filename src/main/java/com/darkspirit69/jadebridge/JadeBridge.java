package com.darkspirit69.jadebridge;

import com.darkspirit69.jadebridge.compat.ArtifactConflictGuard;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import com.darkspirit69.jadebridge.protocol.BlockRequestHandler;
import com.darkspirit69.jadebridge.protocol.EntityRequestHandler;
import com.darkspirit69.jadebridge.protocol.HandshakeHandler;
import com.darkspirit69.jadebridge.protocol.JadeMessageListener;
import com.darkspirit69.jadebridge.provider.ProviderRegistry;
import com.darkspirit69.jadebridge.provider.VanillaProviders;
import com.darkspirit69.jadebridge.session.SessionManager;
import com.darkspirit69.jadebridge.shearable.ShearableState;
import com.darkspirit69.jadebridge.update.UpdateNotifier;
import com.darkspirit69.jadebridge.util.EffectTimes;
import com.darkspirit69.jadebridge.util.Nms;
import com.darkspirit69.jadebridge.util.ReachCheck;
import com.darkspirit69.jadebridge.util.ShearableBlocks;
import org.bstats.bukkit.Metrics;
import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.java.JavaPlugin;

public final class JadeBridge extends JavaPlugin implements Listener {

    private Settings settings;
    private ProviderRegistry providers;
    private SessionManager sessions;
    private ShearableState shearables;
    private EffectTimes effectTimes;
    private UpdateNotifier updateNotifier;

    enum PreflightDecision {
        ALLOWED,
        UNSUPPORTED_PLATFORM,
        WRONG_JAR,
        NO_EVIDENCE
    }

    /**
     * Evaluates a fixed-target artifact in fail-closed priority order. Artifact version
     * equality is independent of whether the running server is otherwise a qualified tuple.
     */
    static PreflightDecision preflightDecision(
            RuntimePlatform family,
            String runningVersion,
            int javaFeature,
            java.util.Set<String> expectedVersions) {
        if (family != RuntimePlatform.PAPER) {
            return PreflightDecision.UNSUPPORTED_PLATFORM;
        }
        if (!expectedVersions.contains(runningVersion)) {
            return PreflightDecision.WRONG_JAR;
        }
        if (!PlatformSupportRegistry.current().allows(family, runningVersion, javaFeature)) {
            return PreflightDecision.NO_EVIDENCE;
        }
        return PreflightDecision.ALLOWED;
    }

    static boolean preflightAllows(
            RuntimePlatform family,
            String runningVersion,
            int javaFeature,
            java.util.Set<String> expectedVersions) {
        return preflightDecision(family, runningVersion, javaFeature, expectedVersions)
                == PreflightDecision.ALLOWED;
    }

    /** Defense in depth at the sole fixed-target NMS initialization handoff. */
    static void initializeFixedTargetNms(
            RuntimePlatform family,
            String runningVersion,
            int javaFeature,
            java.util.Set<String> expectedVersions,
            Runnable nmsInitialization) {
        if (!preflightAllows(family, runningVersion, javaFeature, expectedVersions)) {
            throw new IllegalStateException("Fixed-target NMS initialization refused by platform preflight");
        }
        nmsInitialization.run();
    }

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
        // This preflight uses only public server metadata. Reject unsupported platforms and
        // mismatched versions before initializing the target-specific NMS bridge.
        String runningVersion = getServer().getMinecraftVersion();
        RuntimePlatform runtimePlatform = RuntimePlatform.detect(getServer().getName(), getServer().getVersion());
        // The embedded JadeBridgeRuntime payload is a Paper-NMS artifact already qualified by
        // the universal bootstrap's registry gate (Purpur/Folia cells select it only when the
        // exact tuple is allowed). Its host brand does not change the NMS lane, so the
        // fixed-target preflight evaluates the payload as PAPER.
        if ("JadeBridgeRuntime".equals(getPluginMeta().getName())) {
            runtimePlatform = RuntimePlatform.PAPER;
        }
        java.util.Set<String> expectedVersions =
                com.darkspirit69.jadebridge.compat.PlatformCompat.targetMinecraftVersions();
        int javaFeature = Runtime.version().feature();
        PreflightDecision decision = preflightDecision(
                runtimePlatform, runningVersion, javaFeature, expectedVersions);
        String rejectionMessage = switch (decision) {
            case ALLOWED -> null;
            case UNSUPPORTED_PLATFORM ->
                    "This JadeBridge artifact currently requires a qualified Paper server; detected "
                            + runtimePlatform + " (" + getServer().getName()
                            + "). NMS initialization was not attempted.";
            case WRONG_JAR -> "This JadeBridge build targets Minecraft "
                    + String.join(" or ", expectedVersions)
                    + ", but the server is running Minecraft " + runningVersion
                    + ". Install JadeBridge-" + getPluginMeta().getVersion() + "-mc" + runningVersion + ".jar instead.";
            case NO_EVIDENCE -> "No evidence-backed JadeBridge tuple for Paper Minecraft " + runningVersion
                    + " on Java " + javaFeature + "; NMS initialization was not attempted.";
        };
        if (rejectionMessage != null) {
            getLogger().severe(rejectionMessage);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // NMS initialization must not happen in onLoad: the version/platform preflight above
        // has to complete before the target-specific implementation is initialized.
        initializeFixedTargetNms(runtimePlatform, runningVersion, javaFeature, expectedVersions, Nms::init);
        registerPermissions();
        saveDefaultConfig();
        settings = new Settings();
        try {
            settings.load(this);
        } catch (RuntimeException e) {
            // A malformed/pre-C9 config.yml must fail soft to defaults and
            // warn — never skip listener setup after an "Enabling…" line
            // (C10 Part 2, F2).
            settings = new Settings();
            com.darkspirit69.jadebridge.universal.StageLog.failure(this, "enable config load failed",
                    "continuing with defaults — listener setup unaffected (" + e + ")", e);
        }
        updateNotifier = new UpdateNotifier(this);
        if (settings.isBStatsEnabled()) {
            new Metrics(this, 34905);
        }

        providers = VanillaProviders.create();
        sessions = new SessionManager();
        shearables = new ShearableState();
        ReachCheck reach = new ReachCheck(settings::positionDeviation);

        HandshakeHandler handshake = new HandshakeHandler(this, settings, providers, sessions, shearables);
        BlockRequestHandler blockRequests = new BlockRequestHandler(this, settings, providers, sessions, reach);
        EntityRequestHandler entityRequests = new EntityRequestHandler(this, settings, providers, sessions, reach);
        JadeMessageListener listener = new JadeMessageListener(this, settings, handshake, blockRequests, entityRequests);

        var messenger = getServer().getMessenger();
        messenger.registerIncomingPluginChannel(this, JadeProtocol.CHANNEL_CLIENT_HANDSHAKE, listener);
        messenger.registerIncomingPluginChannel(this, JadeProtocol.CHANNEL_REQUEST_BLOCK, listener);
        messenger.registerIncomingPluginChannel(this, JadeProtocol.CHANNEL_REQUEST_ENTITY, listener);
        messenger.registerOutgoingPluginChannel(this, JadeProtocol.CHANNEL_SERVER_HANDSHAKE);
        messenger.registerOutgoingPluginChannel(this, JadeProtocol.CHANNEL_RECEIVE_DATA);

        getServer().getPluginManager().registerEvents(listener, this);
        getServer().getPluginManager().registerEvents(this, this);
        effectTimes = new EffectTimes(providers.runtime().effectClock());
        getServer().getPluginManager().registerEvents(effectTimes, this);
        // The ONE status-GUI listener for payload eras (the universal bootstrap
        // skips its copy while JadeBridgeRuntime is present).
        getServer().getPluginManager().registerEvents(
                new com.darkspirit69.jadebridge.universal.StatusGuiListener(player -> {
                    if (updateNotifier != null) {
                        updateNotifier.sendUpdateLink(player);
                    } else {
                        player.sendMessage("update check: unavailable"
                                + " (update service not wired in this artifact)");
                    }
                }), this);

        boolean debugOn = settings.isDebug();
        com.darkspirit69.jadebridge.universal.StageLog.debug(this, debugOn, "enable config loaded",
                "enabled=" + settings.isEnabled() + ", debug=" + debugOn
                        + ", rate limits block=" + settings.blockRequestLimit()
                        + "/s entity=" + settings.entityRequestLimit()
                        + "/s, max-position-deviation=" + settings.positionDeviation());
        com.darkspirit69.jadebridge.universal.StageLog.debug(this, debugOn,
                "enable listeners registered",
                "events=[JadeMessageListener, JadeBridge, EffectTimes, StatusGuiListener],"
                        + " channels in=[" + JadeProtocol.CHANNEL_CLIENT_HANDSHAKE + ", "
                        + JadeProtocol.CHANNEL_REQUEST_BLOCK + ", " + JadeProtocol.CHANNEL_REQUEST_ENTITY
                        + "], channels out=[" + JadeProtocol.CHANNEL_SERVER_HANDSHAKE + ", "
                        + JadeProtocol.CHANNEL_RECEIVE_DATA + "]");
        com.darkspirit69.jadebridge.universal.StageLog.debug(this, debugOn, "enable providers",
                "block=" + providers.blockProviderCount() + ", entity=" + providers.entityProviderCount()
                        + " (ids: /jadebridge providers)");

        // An embedded target plugin may be enabled after ServerLoadEvent has already fired.
        // Computing here is safe once plugins are enabled and ensures its first Jade ping is useful.
        recomputeShearableBlocks();

        getServer().getGlobalRegionScheduler().runDelayed(this, task -> {
            for (var player : getServer().getOnlinePlayers()) {
                player.getScheduler().run(this, playerTask -> {
                    if (player.hasPermission("jadebridge.admin")) {
                        updateNotifier.notifyIfUpdateAvailable(player);
                    }
                }, null);
            }
        }, 20L * 10L);

        String protocol = JadeProtocol.protocolVersion();
        getSLF4JLogger().info("JadeBridge enabled for Minecraft " + runningVersion + ": protocol "
                + (protocol == null ? "legacy server_ping_v1" : protocol) + ", "
                + providers.blockProviderCount() + " block and "
                + providers.entityProviderCount() + " entity data providers");
        com.darkspirit69.jadebridge.universal.StageLog.debug(this, settings.isDebug(),
                "enable complete",
                "JadeBridge " + getDescription().getVersion() + " active for Minecraft "
                        + runningVersion + " (payload era)");
    }

    @Override
    public void onDisable() {
        if (updateNotifier != null) {
            updateNotifier.close();
        }
        if (providers != null) {
            providers.runtime().close();
        }
        if (shearables != null) {
            shearables.invalidate();
        }
        if (sessions != null) {
            sessions.clear();
        }
        settings = null;
        providers = null;
        sessions = null;
        shearables = null;
        effectTimes = null;
        updateNotifier = null;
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
        String subcommand = args.length == 0 ? "status" : args[0].toLowerCase(java.util.Locale.ROOT);
        switch (subcommand) {
            case "status" -> sendStatusText(sender);
            case "providers" -> {
                sender.sendMessage("Block providers: " + providers.blockProviderIds().stream()
                        .map(Object::toString).collect(java.util.stream.Collectors.joining(", ")));
                sender.sendMessage("Entity providers: " + providers.entityProviderIds().stream()
                        .map(Object::toString).collect(java.util.stream.Collectors.joining(", ")));
            }
            case "reload" -> {
                try {
                    settings.load(this);
                    sessions.clearCounters();
                    sender.sendMessage("JadeBridge configuration reloaded.");
                } catch (RuntimeException e) {
                    // A malformed config.yml must fail soft to the previous
                    // settings — never crash the command (C10 Part 2, F2).
                    getLogger().log(java.util.logging.Level.WARNING,
                            "JadeBridge configuration reload failed (" + e + "); keeping previous settings", e);
                    sender.sendMessage("JadeBridge configuration reload failed (" + e
                            + "); keeping previous settings.");
                }
            }
            case "update" -> updateNotifier.checkNow(sender);
            case "debug" -> handleDebugCommand(sender, args);
            default -> sender.sendMessage("Usage: /jadebridge <status|providers|reload|update|debug [on|off]>");
        }
        return true;
    }

    /**
     * The {@code status} subcommand: headline text plus the chest GUI for
     * players (extracted from {@link #onCommand}; behaviour unchanged).
     */
    private void sendStatusText(CommandSender sender) {
        String protocol = JadeProtocol.protocolVersion();
        String headline = "JadeBridge " + getDescription().getVersion() + " — Minecraft "
                + getServer().getMinecraftVersion() + " / Jade "
                + (protocol == null ? "legacy server_ping_v1" : "protocol " + protocol);
        String detail = "Providers: " + (providers == null ? 0 : providers.blockProviderCount())
                + " block, " + (providers == null ? 0 : providers.entityProviderCount())
                + " entity; sessions: " + (sessions == null ? 0 : sessions.activeSessions());
        // Players get the chest GUI (per-era renderer compiled against this
        // payload's exact bundle) plus the headline; console keeps the text form.
        if (sender instanceof org.bukkit.entity.Player player
                && openStatusGui(player, headline, protocol)) {
            sender.sendMessage(headline);
        } else {
            sender.sendMessage(headline);
            sender.sendMessage(detail);
        }
    }

    /**
     * The {@code debug} subcommand: optional on/off argument with config.yml
     * persistence, then the current state (extracted from
     * {@link #onCommand}; behaviour unchanged).
     */
    private void handleDebugCommand(CommandSender sender, String[] args) {
        if (args.length == 2 && (args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("off"))) {
            boolean enabled = args[1].equalsIgnoreCase("on");
            settings.setDebug(enabled);
            // Persist to config.yml so the flag survives restarts —
            // /jadebridge debug now works on every era (C10 Part 1).
            getConfig().set("debug", enabled);
            saveConfig();
        }
        sender.sendMessage("JadeBridge debug logging is " + (settings.isDebug() ? "on" : "off")
                + ". Use /jadebridge debug <on|off>.");
    }

    /**
     * Payload-era chest status GUI. Compiled inside each payload module against
     * that module's exact bundle (the C8 per-era proof), using the adventure
     * inventory surface those runtimes share. Returns false on any linkage or
     * API failure so the caller falls back to the text form.
     */
    private boolean openStatusGui(org.bukkit.entity.Player player, String headline, String protocol) {
        try {
            player.getScheduler().run(this, task -> {
                if (!player.isOnline()) {
                    return;
                }
                org.bukkit.inventory.Inventory inventory = org.bukkit.Bukkit.createInventory(
                        null, 27, net.kyori.adventure.text.Component.text(
                                "JadeBridge " + getDescription().getVersion()));
                setItem(inventory, 4, org.bukkit.Material.PAPER,
                        "JadeBridge " + getDescription().getVersion(),
                        java.util.List.of(getPluginArtifactLine()));
                setItem(inventory, 10, org.bukkit.Material.RECOVERY_COMPASS,
                        "PAPER " + getServer().getMinecraftVersion(),
                        java.util.List.of("adapter: payload JadeBridge",
                                "era: " + (protocol == null
                                        ? "legacy server_ping_v1" : "protocol " + protocol)));
                setItem(inventory, 12, org.bukkit.Material.CLOCK, "update",
                        java.util.List.of(updateNotifier == null
                                ? "update service not wired in this artifact"
                                : "run /jadebridge version for an async check (6h cache)"));
                setItem(inventory, 13, org.bukkit.Material.PLAYER_HEAD,
                        "sessions (Jade handshake)",
                        java.util.List.of(sessions == null
                                ? "not tracked" : Integer.toString(sessions.activeSessions())));
                setItem(inventory, 14, org.bukkit.Material.HOPPER, "providers",
                        java.util.List.of(
                                "block: " + (providers == null ? 0 : providers.blockProviderCount())
                                        + " registered, "
                                        + (providers == null ? 0 : providers.blockProviderIds().size())
                                        + " advertised",
                                "entity: " + (providers == null ? 0 : providers.entityProviderCount())
                                        + " registered, "
                                        + (providers == null ? 0 : providers.entityProviderIds().size())
                                        + " advertised"));
                setItem(inventory, 16, org.bukkit.Material.REDSTONE, "debug / uptime",
                        java.util.List.of("debug: " + (settings != null && settings.isDebug() ? "on" : "off"),
                                "uptime: " + formatUptime(java.lang.management.ManagementFactory
                                                .getRuntimeMXBean().getUptime())));
                EvidenceSplit split = payloadEvidenceSplit();
                setItem(inventory, 21, org.bukkit.Material.LIME_STAINED_GLASS_PANE,
                        "works (evidence-backed)", split.works);
                setItem(inventory, 23, org.bukkit.Material.RED_STAINED_GLASS_PANE,
                        "doesn't work / not verified", split.gaps);
                setItem(inventory, com.darkspirit69.jadebridge.universal.StatusGui.CLOSE_SLOT,
                        org.bukkit.Material.BARRIER, "close",
                        java.util.List.of("closes this status inventory"));
                // Identity marker: the ONE shared StatusGuiListener acts only
                // on inventories opened through this path (C10 Part 3).
                com.darkspirit69.jadebridge.universal.StatusGui.markOpened(inventory);
                player.openInventory(inventory);
            }, null);
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static final class EvidenceSplit {
        final java.util.List<String> works;
        final java.util.List<String> gaps;

        EvidenceSplit(java.util.List<String> works, java.util.List<String> gaps) {
            this.works = works;
            this.gaps = gaps;
        }
    }

    /** Registry-derived works/doesn't split; same checked-in evidence as the universal status. */
    private EvidenceSplit payloadEvidenceSplit() {
        java.util.List<String> works = new java.util.ArrayList<>();
        java.util.List<String> gaps = new java.util.ArrayList<>();
        com.darkspirit69.jadebridge.compat.PlatformSupportRegistry registry =
                com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.current();
        String mc = getServer().getMinecraftVersion();
        for (var entry : registry.entries()) {
            var tuple = entry.tuple();
            if (tuple.artifactKind() != com.darkspirit69.jadebridge.compat.ArtifactKind.PAPER_FAMILY
                    || tuple.family() != com.darkspirit69.jadebridge.compat.RuntimePlatform.PAPER
                    || !tuple.minecraftVersion().equals(mc)) {
                continue;
            }
            var evidence = entry.evidence();
            addEvidence(works, gaps, "build", evidence.build());
            addEvidence(works, gaps, "artifact", evidence.artifact());
            addEvidence(works, gaps, "startup", evidence.startup());
            addEvidence(works, gaps, "shutdown", evidence.shutdown());
            addEvidence(works, gaps, "handshake", evidence.handshake());
            addEvidence(works, gaps, "block/entity requests", evidence.requests());
            addEvidence(works, gaps, "visible behavior", evidence.visibleBehavior());
            addEvidence(works, gaps, "threading", evidence.threading());
            break;
        }
        gaps.add("visual rendering not verified (docs/JADE_CLIENT_VALIDATION.md, Evidence boundary)");
        gaps.add("Jade client not executed in CI — client-visible behavior stays unverified"
                + " (docs/JADE_CLIENT_VALIDATION.md, Evidence boundary)");
        return new EvidenceSplit(java.util.List.copyOf(works), java.util.List.copyOf(gaps));
    }

    private static void addEvidence(java.util.List<String> works, java.util.List<String> gaps,
            String label, com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.EvidenceItem item) {
        if (item.status() == com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.EvidenceStatus.PASS) {
            works.add(label + ": " + item.reference());
        } else {
            gaps.add(label + " not verified (" + item.status() + ") — " + item.reference());
        }
    }

    private static String formatUptime(long millis) {
        long totalSeconds = Math.max(0, millis) / 1000;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) {
            return hours + "h " + minutes + "m";
        }
        if (minutes > 0) {
            return minutes + "m " + seconds + "s";
        }
        return seconds + "s";
    }

    private String getPluginArtifactLine() {
        try {
            return getFile().getName() + " (sha256 recorded in the CI run summary)";
        } catch (RuntimeException | LinkageError e) {
            return "artifact sha256 recorded in the CI run summary";
        }
    }

    private static void setItem(org.bukkit.inventory.Inventory inventory, int slot,
            org.bukkit.Material material, String name, java.util.List<String> lore) {
        org.bukkit.inventory.ItemStack item = new org.bukkit.inventory.ItemStack(material);
        org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(net.kyori.adventure.text.Component.text(name));
            java.util.List<net.kyori.adventure.text.Component> components = new java.util.ArrayList<>();
            for (String line : lore) {
                components.add(net.kyori.adventure.text.Component.text(line));
            }
            meta.lore(components);
            item.setItemMeta(meta);
        }
        inventory.setItem(slot, item);
    }

    @EventHandler
    public void onPlayerQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        if (sessions != null) {
            sessions.remove(event.getPlayer().getUniqueId());
        }
        if (providers != null) {
            providers.runtime().playerQuit(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        var player = event.getPlayer();
        // Join-stage instrumentation (C10 Part 1): identical line on every era.
        com.darkspirit69.jadebridge.universal.StageLog.debug(this,
                settings != null && settings.isDebug(),
                "player JOIN received",
                "name=" + player.getName() + ", listening channels="
                        + player.getListeningPluginChannels());
        if (!player.hasPermission("jadebridge.admin")) {
            return;
        }
        player.getScheduler().runDelayed(this, task -> {
            if (player.isOnline() && player.hasPermission("jadebridge.admin")) {
                updateNotifier.notifyIfUpdateAvailable(player);
            }
        }, null, 20L * 3L);
    }

    @EventHandler
    public void onServerLoad(ServerLoadEvent event) {
        recomputeShearableBlocks();
    }

    @EventHandler
    public void onResourcesReloaded(ServerResourcesReloadedEvent event) {
        shearables.invalidate();
        recomputeShearableBlocks();
    }

    private void registerPermissions() {
        var pluginManager = getServer().getPluginManager();
        if (pluginManager.getPermission("jadebridge.admin") == null) {
            pluginManager.addPermission(new Permission("jadebridge.admin", PermissionDefault.OP));
        }
    }

    private void recomputeShearableBlocks() {
        if (shearables == null || shearables.snapshot().valid()) {
            return;
        }
        try {
            var collected = ShearableBlocks.compute(net.minecraft.server.MinecraftServer.getServer());
            shearables.replace(collected);
            getSLF4JLogger().info("Collected " + collected.size() + " shearable blocks for the Jade handshake");
        } catch (Exception e) {
            getSLF4JLogger().warn("Could not collect shearable blocks; Jade handshakes will be rejected until a valid snapshot is collected", e);
        }
    }

    public Settings settings() {
        return settings;
    }

    public ProviderRegistry providers() {
        return providers;
    }

    public SessionManager sessions() {
        return sessions;
    }

    public UpdateNotifier updateNotifier() {
        return updateNotifier;
    }
}
