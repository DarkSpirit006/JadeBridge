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
        settings.load(this);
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
            case "status" -> {
                String protocol = JadeProtocol.protocolVersion();
                sender.sendMessage("JadeBridge " + getDescription().getVersion() + " — Minecraft "
                        + getServer().getMinecraftVersion() + " / Jade "
                        + (protocol == null ? "legacy server_ping_v1" : "protocol " + protocol));
                sender.sendMessage("Providers: " + (providers == null ? 0 : providers.blockProviderCount())
                        + " block, " + (providers == null ? 0 : providers.entityProviderCount())
                        + " entity; sessions: " + (sessions == null ? 0 : sessions.activeSessions()));
            }
            case "providers" -> {
                sender.sendMessage("Block providers: " + providers.blockProviderIds().stream()
                        .map(Object::toString).collect(java.util.stream.Collectors.joining(", ")));
                sender.sendMessage("Entity providers: " + providers.entityProviderIds().stream()
                        .map(Object::toString).collect(java.util.stream.Collectors.joining(", ")));
            }
            case "reload" -> {
                settings.load(this);
                sessions.clearCounters();
                sender.sendMessage("JadeBridge configuration reloaded.");
            }
            case "update" -> updateNotifier.checkNow(sender);
            case "debug" -> {
                if (args.length == 2 && (args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("off"))) {
                    settings.setDebug(args[1].equalsIgnoreCase("on"));
                }
                sender.sendMessage("JadeBridge debug logging is " + (settings.isDebug() ? "on" : "off")
                        + ". Use /jadebridge debug <on|off>.");
            }
            default -> sender.sendMessage("Usage: /jadebridge <status|providers|reload|update|debug [on|off]>");
        }
        return true;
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
