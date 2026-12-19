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
        settings.load(plugin);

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

        enabled = true;
        // Nested/experimental plugins can enable after ServerLoadEvent has fired.
        recomputeShearableBlocks();
        plugin.getLogger().info("Paper 26.4 Jade adapter registered: " + providers.blockProviderCount()
                + " block and " + providers.entityProviderCount() + " entity providers, Jade protocol "
                + JadeProtocol.protocolVersion());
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
