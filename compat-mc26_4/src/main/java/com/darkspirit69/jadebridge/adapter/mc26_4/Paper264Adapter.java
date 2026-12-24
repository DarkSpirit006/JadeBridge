package com.darkspirit69.jadebridge.adapter.mc26_4;

import com.darkspirit69.jadebridge.JadeProtocol;
import com.darkspirit69.jadebridge.Settings;
import com.darkspirit69.jadebridge.protocol.BlockRequestHandler;
import com.darkspirit69.jadebridge.protocol.EntityRequestHandler;
import com.darkspirit69.jadebridge.protocol.HandshakeHandler;
import com.darkspirit69.jadebridge.protocol.JadeMessageListener;
import com.darkspirit69.jadebridge.provider.ProviderRegistry;
import com.darkspirit69.jadebridge.provider.VanillaProviders;
import com.darkspirit69.jadebridge.session.SessionManager;
import com.darkspirit69.jadebridge.shearable.ShearableState;
import com.darkspirit69.jadebridge.universal.JadeAdapter;
import com.darkspirit69.jadebridge.util.EffectTimes;
import com.darkspirit69.jadebridge.util.Nms;
import com.darkspirit69.jadebridge.util.ReachCheck;
import com.darkspirit69.jadebridge.util.ShearableBlocks;
import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import java.util.logging.Level;
import net.minecraft.server.MinecraftServer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Java 25 Paper-only adapter for exact Minecraft 26.4. The Java 21 entry point has
 * no symbolic reference to this class; its name is resolved reflectively only after
 * exact platform/version/Java checks pass.
 */
public final class Paper264Adapter implements JadeAdapter, Listener {
    private JavaPlugin plugin;
    private Settings settings;
    private SessionManager sessions;
    private ProviderRegistry providers;
    private ShearableState shearables;
    private JadeMessageListener messageListener;
    private EffectTimes effectTimes;
    private boolean enabled;

    @Override
    public void enable(JavaPlugin plugin) {
        this.plugin = plugin;
        Nms.init();
        registerPermission();
        plugin.saveDefaultConfig();
        settings = new Settings();
        try {
            settings.load(plugin);
        } catch (RuntimeException e) {
            // A malformed/pre-C9 config.yml must fail soft to defaults and
            // warn — never skip listener setup after an "Enabling…" line
            // (C10 Part 2, F2).
            settings = new Settings();
            plugin.getLogger().log(Level.WARNING, "JadeBridge stage enable config load failed ("
                    + e + "); continuing with defaults — listener setup unaffected", e);
        }

        providers = VanillaProviders.create();
        sessions = new SessionManager();
        shearables = new ShearableState();
        ReachCheck reach = new ReachCheck(settings::positionDeviation);
        HandshakeHandler handshake = new HandshakeHandler(plugin, settings, providers, sessions, shearables);
        BlockRequestHandler blocks = new BlockRequestHandler(plugin, settings, providers, sessions, reach);
        EntityRequestHandler entities = new EntityRequestHandler(plugin, settings, providers, sessions, reach);
        messageListener = new JadeMessageListener(plugin, settings, handshake, blocks, entities);

        var messenger = Bukkit.getMessenger();
        messenger.registerIncomingPluginChannel(plugin, JadeProtocol.CHANNEL_CLIENT_HANDSHAKE, messageListener);
        messenger.registerIncomingPluginChannel(plugin, JadeProtocol.CHANNEL_REQUEST_BLOCK, messageListener);
        messenger.registerIncomingPluginChannel(plugin, JadeProtocol.CHANNEL_REQUEST_ENTITY, messageListener);
        messenger.registerOutgoingPluginChannel(plugin, JadeProtocol.CHANNEL_SERVER_HANDSHAKE);
        messenger.registerOutgoingPluginChannel(plugin, JadeProtocol.CHANNEL_RECEIVE_DATA);

        var manager = Bukkit.getPluginManager();
        manager.registerEvents(messageListener, plugin);
        manager.registerEvents(this, plugin);
        effectTimes = new EffectTimes(providers.runtime().effectClock());
        manager.registerEvents(effectTimes, plugin);

        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, settings.isDebug(),
                "enable config loaded",
                "enabled=" + settings.isEnabled() + ", debug=" + settings.isDebug()
                        + ", rate limits block=" + settings.blockRequestLimit()
                        + "/s entity=" + settings.entityRequestLimit()
                        + "/s, max-position-deviation=" + settings.positionDeviation());
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, settings.isDebug(),
                "enable listeners registered",
                "events=[JadeMessageListener, Paper264Adapter, EffectTimes], channels in=["
                        + JadeProtocol.CHANNEL_CLIENT_HANDSHAKE + ", " + JadeProtocol.CHANNEL_REQUEST_BLOCK
                        + ", " + JadeProtocol.CHANNEL_REQUEST_ENTITY + "], channels out=["
                        + JadeProtocol.CHANNEL_SERVER_HANDSHAKE + ", " + JadeProtocol.CHANNEL_RECEIVE_DATA + "]");

        enabled = true;
        // Nested plugins can enable after ServerLoadEvent has fired.
        recomputeShearableBlocks();
        plugin.getLogger().info("Paper 26.4 Jade adapter registered: " + providers.blockProviderCount()
                + " block and " + providers.entityProviderCount() + " entity providers, Jade protocol "
                + JadeProtocol.protocolVersion());
    }

    /**
     * Full command-tree bridge for the 26.4 era: live handshake sessions,
     * provider counts and ids, reload/debug actions from the shared settings,
     * and the adventure-based chest GUI rendered against this era's exact API.
     */
    @Override
    public com.darkspirit69.jadebridge.universal.EraCommandBridge eraCommandBridge() {
        return new com.darkspirit69.jadebridge.universal.EraCommandBridge() {
            @Override
            public String eraLabel() {
                return "Paper 26.4 Jade adapter (protocol "
                        + JadeProtocol.protocolVersion() + ")";
            }

            @Override
            public int activeSessions() {
                return sessions == null ? -1 : sessions.activeSessions();
            }

            @Override
            public java.util.List<String> blockProviderIds() {
                return providers == null ? null
                        : providers.blockProviderIds().stream()
                              .map(java.util.Objects::toString).toList();
            }

            @Override
            public java.util.List<String> entityProviderIds() {
                return providers == null ? null
                        : providers.entityProviderIds().stream()
                              .map(java.util.Objects::toString).toList();
            }

            @Override
            public int blockProviderCount() {
                return providers == null ? -1 : providers.blockProviderCount();
            }

            @Override
            public int entityProviderCount() {
                return providers == null ? -1 : providers.entityProviderCount();
            }

            @Override
            public boolean reload() {
                if (settings == null || plugin == null) {
                    return false;
                }
                settings.load(plugin);
                if (sessions != null) {
                    sessions.clearCounters();
                }
                return true;
            }

            @Override
            public String debugState() {
                return settings == null ? null : (settings.isDebug() ? "on" : "off");
            }

            @Override
            public boolean setDebug(boolean enabled) {
                if (settings == null || plugin == null) {
                    return false;
                }
                settings.setDebug(enabled);
                // Persist to config.yml so the flag survives restarts —
                // /jadebridge debug now works on every era (C10 Part 1).
                plugin.getConfig().set("debug", enabled);
                plugin.saveConfig();
                return true;
            }

            @Override
            public boolean openStatusGui(Player player,
                    com.darkspirit69.jadebridge.universal.StatusModel model) {
                return Paper264Adapter.this.openStatusGui(player, model);
            }
        };
    }

    /** Adventure-based chest renderer; per-era compile against the 26.4 bundle is the proof. */
    private boolean openStatusGui(Player player,
            com.darkspirit69.jadebridge.universal.StatusModel model) {
        if (plugin == null || player == null || model == null) {
            return false;
        }
        try {
            player.getScheduler().run(plugin, task -> {
                if (!player.isOnline()) {
                    return;
                }
                org.bukkit.inventory.Inventory inventory = Bukkit.createInventory(
                        null, 27, net.kyori.adventure.text.Component.text(model.title()));
                setItem(inventory, 4, org.bukkit.Material.PAPER,
                        model.pluginName() + " " + model.pluginVersion(),
                        java.util.List.of(model.artifactLine()));
                setItem(inventory, 10, org.bukkit.Material.RECOVERY_COMPASS, model.tupleLine(),
                        java.util.List.of("adapter: " + model.adapterLabel(),
                                "era: " + model.eraLabel()));
                setItem(inventory, 12, org.bukkit.Material.CLOCK, "update",
                        java.util.List.of(model.updateState()));
                setItem(inventory, 13, org.bukkit.Material.PLAYER_HEAD,
                        "sessions (Jade handshake)",
                        java.util.List.of(model.sessions() >= 0
                                ? Integer.toString(model.sessions())
                                : "not tracked on this era"));
                setItem(inventory, 14, org.bukkit.Material.HOPPER, "providers",
                        java.util.List.of(
                                com.darkspirit69.jadebridge.universal.StatusModel.providerLine(
                                        "block", model.blockProviderCount(), model.blockProviders()),
                                com.darkspirit69.jadebridge.universal.StatusModel.providerLine(
                                        "entity", model.entityProviderCount(), model.entityProviders())));
                setItem(inventory, 16, org.bukkit.Material.REDSTONE, "debug / uptime",
                        java.util.List.of("debug: " + (model.debugState() == null
                                        ? "not tracked on this era" : model.debugState()),
                                "uptime: "
                                        + com.darkspirit69.jadebridge.universal.StatusModel
                                                .formatUptime(model.uptimeMillis())));
                setItem(inventory, 21, org.bukkit.Material.LIME_STAINED_GLASS_PANE,
                        "works (evidence-backed)", model.works());
                setItem(inventory, 23, org.bukkit.Material.RED_STAINED_GLASS_PANE,
                        "doesn't work / not verified", model.doesNotWork());
                player.openInventory(inventory);
            }, null);
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static void setItem(org.bukkit.inventory.Inventory inventory, int slot,
            org.bukkit.Material material, String name,
            java.util.List<String> lore) {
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

    @Override
    public void disable() {
        JavaPlugin activePlugin = plugin;
        if (activePlugin == null) {
            return;
        }
        enabled = false;
        Bukkit.getMessenger().unregisterIncomingPluginChannel(activePlugin);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(activePlugin);
        org.bukkit.event.HandlerList.unregisterAll(activePlugin);
        if (providers != null) {
            providers.runtime().close();
        }
        if (shearables != null) {
            shearables.invalidate();
        }
        if (sessions != null) {
            sessions.clear();
        }
        plugin = null;
        settings = null;
        sessions = null;
        providers = null;
        shearables = null;
        messageListener = null;
        effectTimes = null;
        activePlugin.getLogger().info("Paper 26.4 Jade adapter stopped; channels and listeners unregistered.");
    }

    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        if (sessions != null) {
            sessions.remove(event.getPlayer().getUniqueId());
        }
        if (providers != null) {
            providers.runtime().playerQuit(event.getPlayer().getUniqueId());
        }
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

    private void registerPermission() {
        if (Bukkit.getPluginManager().getPermission("jadebridge.admin") == null) {
            Bukkit.getPluginManager().addPermission(new Permission("jadebridge.admin", PermissionDefault.OP));
        }
    }

    private void recomputeShearableBlocks() {
        if (!enabled || shearables == null || shearables.snapshot().valid()) {
            return;
        }
        try {
            var collected = ShearableBlocks.compute(MinecraftServer.getServer());
            shearables.replace(collected);
            plugin.getLogger().info("Collected " + collected.size()
                    + " shearable blocks for the Jade handshake");
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not collect shearable blocks; Jade handshakes will be rejected until a valid snapshot is collected", e);
        }
    }
}
