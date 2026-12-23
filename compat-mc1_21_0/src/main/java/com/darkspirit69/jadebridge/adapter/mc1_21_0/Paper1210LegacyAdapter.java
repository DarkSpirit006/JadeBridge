package com.darkspirit69.jadebridge.adapter.mc1_21_0;

import com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol.Jade15_1_5BlockRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol.Jade15_1_5EntityRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol.Jade15_1_5ResponseCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol.Jade15_1_5ShearableBlockCollector;
import com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol.LegacyHandshakeRegistry;
import com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol.LegacyRequestPolicy;
import com.darkspirit69.jadebridge.legacy.Jade15_1_5ServerPingCodec;
import com.darkspirit69.jadebridge.universal.JadeAdapter;
import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.Nameable;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.Messenger;
import org.bukkit.plugin.messaging.PluginMessageListener;

/** Jade 15.1.5 / Paper 1.21.0 adapter; wire contracts pinned to the upstream 15.1.5 tag. */
public final class Paper1210LegacyAdapter implements JadeAdapter, Listener, PluginMessageListener {

    /**
     * Universal command-tree data for the 15.1.5 ping era. This era's handshake
     * does not advertise provider id lists, so those stay honestly untracked;
     * sessions come from the shared ping registry and the GUI is the shared
     * legacy chest renderer compiled against this module's own bundle.
     */
    @Override
    public com.darkspirit69.jadebridge.universal.EraCommandBridge eraCommandBridge() {
        return new com.darkspirit69.jadebridge.universal.EraCommandBridge() {
            @Override
            public String eraLabel() {
                return "Paper 1.21.0 Jade 15.1.5 (legacy server_ping_v1)";
            }

            @Override
            public int activeSessions() {
                return handshakes.activeCount();
            }

            @Override
            public String debugState() {
                JavaPlugin active = plugin;
                if (active == null) {
                    return null;
                }
                return active.getConfig().getBoolean("debug", false) ? "on" : "off";
            }

            @Override
            public boolean setDebug(boolean enabled) {
                JavaPlugin active = plugin;
                if (active == null) {
                    return false;
                }
                // Effective immediately and persisted to config.yml so the flag
                // survives restarts (C10 Part 1: debug works on every era).
                active.getConfig().set("debug", enabled);
                active.saveConfig();
                return true;
            }

            @Override
            public boolean openStatusGui(Player player,
                    com.darkspirit69.jadebridge.universal.StatusModel model) {
                if (plugin == null || player == null) {
                    return false;
                }
                try {
                    // Player entity scheduler: Folia-safe on Paper and Folia alike.
                    player.getScheduler().run(plugin, task -> {
                        if (player.isOnline()) {
                            com.darkspirit69.jadebridge.universal.StatusGui.openNow(player, model);
                        }
                    }, null);
                    return true;
                } catch (RuntimeException | LinkageError e) {
                    return false;
                }
            }
        };
    }

    private static final String SERVER_PING = LegacyHandshakeRegistry.SERVER_PING_CHANNEL;
    private static final String REQUEST_BLOCK = "jade:request_block";
    private static final String REQUEST_ENTITY = "jade:request_entity";
    private static final String RECEIVE_DATA = "jade:receive_data";
    private static final Method TADPOLE_GROWTH_METHOD = findTadpoleGrowthMethod();

    private final LegacyHandshakeRegistry handshakes = new LegacyHandshakeRegistry();
    private final LegacyRequestPolicy requestPolicy = new LegacyRequestPolicy();
    private volatile List<Integer> shearableBlockRegistryIds;
    private JavaPlugin plugin;

    /**
     * Resolves the server level through {@code Entity#level()}, the declaring type present
     * on every supported runtime (descriptor {@code Entity.level():Level} + checkcast), rather
     * than the vanilla zero-arg {@code ServerPlayer.serverLevel()} whose constant-pool owner
     * is the receiver's static type. Same descriptor-stable pattern as the shared
     * Paper1216Adapter helper the per-era linkage audit gates.
     */
    private static ServerLevel serverLevel(ServerPlayer player) {
        return (ServerLevel) ((Entity) player).level();
    }

    @Override
    public void enable(JavaPlugin plugin) {
        this.plugin = plugin;
        Messenger messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, SERVER_PING);
        messenger.registerOutgoingPluginChannel(plugin, RECEIVE_DATA);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_BLOCK, this);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_ENTITY, this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, debugOn(),
                "enable listeners registered",
                "events=[Paper1210LegacyAdapter], channels out=[" + SERVER_PING + ", " + RECEIVE_DATA
                        + "], channels in=[" + REQUEST_BLOCK + ", " + REQUEST_ENTITY + "]");
        MinecraftServer server = ((CraftServer) Bukkit.getServer()).getServer();
        plugin.getLogger().info("Paper 1.21 shearable lookup uses MinecraftServer.reloadableRegistries() "
                + "after resource loading and refreshes on ServerResourcesReloadedEvent.");
        List<Integer> shearableBlocks = shearableBlockIds(server);
        plugin.getLogger().info("Validated " + shearableBlocks.size()
                + " Jade 15.1.5 shearable block registry IDs against the active loot tables.");
        for (Player player : Bukkit.getOnlinePlayers()) sendPingIfReady(player);
        plugin.getLogger().info("Paper 1.21.0 Jade 15.1.5 adapter registered; legacy ping, block/entity requests enabled.");
    }

    @Override
    public void disable() {
        JavaPlugin active = plugin;
        if (active == null) return;
        Messenger messenger = Bukkit.getMessenger();
        messenger.unregisterIncomingPluginChannel(active, REQUEST_BLOCK, this);
        messenger.unregisterIncomingPluginChannel(active, REQUEST_ENTITY, this);
        messenger.unregisterOutgoingPluginChannel(active, SERVER_PING);
        messenger.unregisterOutgoingPluginChannel(active, RECEIVE_DATA);
        org.bukkit.event.HandlerList.unregisterAll(this);
        handshakes.clear();
        requestPolicy.clear();
        shearableBlockRegistryIds = null;
        plugin = null;
        active.getLogger().info("Paper 1.21.0 Jade 15.1.5 adapter stopped.");
    }

    /** Effective debug flag for this era's stage lines ({@code config.yml debug}). */
    private boolean debugOn() {
        JavaPlugin active = plugin;
        return active != null && active.getConfig().getBoolean("debug", false);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, debugOn(),
                "player JOIN received",
                "name=" + player.getName() + ", listening channels=" + player.getListeningPluginChannels());
        sendPingIfReady(player);
    }

    @EventHandler
    public void onResourcesReloaded(ServerResourcesReloadedEvent event) {
        shearableBlockRegistryIds = null;
        JavaPlugin active = plugin;
        if (active == null) return;
        try {
            shearableBlockIds(((CraftServer) Bukkit.getServer()).getServer());
        } catch (RuntimeException e) {
            active.getLogger().log(Level.SEVERE,
                    "Could not rebuild the Jade 15.1.5 shearable list from reloaded server loot registries; "
                            + "the adapter will not send an empty or stale list.", e);
        }
    }

    @EventHandler
    public void onChannelRegistered(PlayerRegisterChannelEvent event) {
        Player player = event.getPlayer();
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, debugOn(),
                "player CHANNEL_REGISTER received",
                "channel=" + event.getChannel() + ", player=" + player.getName());
        if (SERVER_PING.equals(event.getChannel())) sendPingIfReady(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        handshakes.onQuit(id);
        requestPolicy.onQuit(id);
    }

    private void sendPingIfReady(Player player) {
        attemptServerPing(player, true);
    }

    /**
     * One-shot ping push with F3 hardening: a send that throws releases the
     * one-shot claim and schedules ONE delayed retry, so a transient failure
     * inside the event handler can never permanently strand the session —
     * Jade never retries its handshake (C10 Part 2, F3).
     */
    private void attemptServerPing(Player player, boolean allowRetry) {
        JavaPlugin active = plugin;
        if (active == null || !handshakes.onChannelRegistered(
                player.getUniqueId(), SERVER_PING, player.getListeningPluginChannels().contains(SERVER_PING))) {
            return;
        }
        try {
            ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
            byte[] ping = Jade15_1_5ServerPingCodec.encode(new Jade15_1_5ServerPingCodec.ServerPing(
                    "", shearableBlockIds(((CraftServer) Bukkit.getServer()).getServer())));
            player.sendPluginMessage(active, SERVER_PING, ping);
        } catch (RuntimeException | LinkageError e) {
            handshakes.unmarkHandshaken(player.getUniqueId());
            com.darkspirit69.jadebridge.universal.StageLog.failure(active, "player handshake FAILED",
                    "server_ping_v1 push to " + player.getName() + " threw (" + e + ")"
                            + (allowRetry ? "; one retry scheduled" : "; no retry left"), e);
            if (allowRetry) {
                schedulePingRetry(player);
            }
            return;
        }
        com.darkspirit69.jadebridge.universal.StageLog.debug(active, debugOn(),
                "player handshake COMPLETED",
                "era=Paper 1.21.0 Jade 15.1.5, player=" + player.getName() + ", channel=" + SERVER_PING);
        active.getLogger().info("Sent Jade 15.1.5 server_ping_v1 to " + player.getName());
    }

    /** One delayed, Folia-safe retry after a failed push; never loops. */
    private void schedulePingRetry(Player player) {
        JavaPlugin active = plugin;
        if (active == null) {
            return;
        }
        try {
            player.getScheduler().run(active, task -> {
                if (plugin != null && player.isOnline()) {
                    attemptServerPing(player, false);
                }
            }, null);
        } catch (RuntimeException | LinkageError e) {
            com.darkspirit69.jadebridge.universal.StageLog.failure(active, "player handshake FAILED",
                    "retry could not be scheduled for " + player.getName(), e);
        }
    }

    private List<Integer> shearableBlockIds(MinecraftServer server) {
        List<Integer> cached = shearableBlockRegistryIds;
        if (cached != null) {
            return cached;
        }
        synchronized (this) {
            cached = shearableBlockRegistryIds;
            if (cached == null) {
                try {
                    cached = Jade15_1_5ShearableBlockCollector.collect(server.reloadableRegistries()).stream()
                            .map(BuiltInRegistries.BLOCK::getId)
                            .toList();
                } catch (RuntimeException e) {
                    JavaPlugin active = plugin;
                    if (active != null) {
                        active.getLogger().log(Level.SEVERE,
                                "Jade 15.1.5 shearable collection failed using "
                                        + "MinecraftServer.reloadableRegistries().getLootTable(ResourceKey); "
                                        + "refusing to advertise a missing/empty loot-table result.", e);
                    }
                    throw e;
                }
                shearableBlockRegistryIds = cached;
                if (plugin != null) {
                    plugin.getLogger().info("Collected " + cached.size()
                            + " Jade 15.1.5 shearable blocks from active loot tables.");
                }
            }
        }
        return cached;
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] bytes) {
        JavaPlugin active = plugin;
        if (active == null || (!REQUEST_BLOCK.equals(channel) && !REQUEST_ENTITY.equals(channel))) {
            return;
        }
        byte[] copy = bytes.clone();
        Runnable task = REQUEST_BLOCK.equals(channel)
                ? () -> handleBlock(player, copy) : () -> handleEntity(player, copy);
        // Region-safe dispatch: run inline when the current thread owns the player's region
        // (the Paper main thread always does), otherwise schedule on the player's region
        // scheduler. Bukkit.getScheduler().runTask throws UnsupportedOperationException on
        // Folia, and Bukkit.isPrimaryThread() does not identify the owning region.
        if (Bukkit.isOwnedByCurrentRegion(player)) {
            task.run();
        } else {
            player.getScheduler().run(active, schedulerTask -> task.run(), null);
        }
    }

    private boolean admit(Player player, byte[] bytes, boolean entity) {
        UUID id = player.getUniqueId();
        boolean handshaken = handshakes.isHandshaken(id);
        long now = System.currentTimeMillis();
        boolean receiveChannelRegistered = player.getListeningPluginChannels().contains(RECEIVE_DATA);
        return plugin != null && (entity
                ? requestPolicy.admitEntity(id, bytes.length, handshaken, receiveChannelRegistered, now)
                : requestPolicy.admit(id, bytes.length, handshaken, receiveChannelRegistered, now));
    }

    private void handleBlock(Player bukkitPlayer, byte[] bytes) {
        if (!admit(bukkitPlayer, bytes, false)) return;
        try {
            ServerPlayer player = ((CraftPlayer) bukkitPlayer).getHandle();
            var request = Jade15_1_5BlockRequestCodec.decode(bytes, serverLevel(player).registryAccess());
            BlockPos pos = request.hit().getBlockPos();
            // Cross-region hover reads are refused before any block state or block-entity access.
            if (!Bukkit.isOwnedByCurrentRegion(serverLevel(player).getWorld(),
                    pos.getX() >> 4, pos.getZ() >> 4, 1)) {
                return;
            }
            boolean loaded = serverLevel(player).hasChunkAt(pos);
            if (!LegacyRequestPolicy.canReadBlock(pos.distToCenterSqr(player.position()),
                    player.blockInteractionRange(), loaded)) return;
            BlockState state = serverLevel(player).getBlockState(pos);
            if (state.isAir()) return;
            Tag givenName = null;
            BlockEntity blockEntity = serverLevel(player).getBlockEntity(pos);
            if (blockEntity instanceof Nameable nameable) {
                Component name = null;
                if (blockEntity instanceof ChestBlockEntity && state.getBlock() instanceof ChestBlock) {
                    MenuProvider menu = state.getMenuProvider(serverLevel(player), pos);
                    if (menu != null) name = menu.getDisplayName();
                } else if (nameable.hasCustomName()) {
                    name = nameable.getDisplayName();
                }
                if (name != null) {
                    givenName = ComponentSerialization.CODEC.encodeStart(
                            RegistryOps.create(NbtOps.INSTANCE, serverLevel(player).registryAccess()), name)
                            .result().orElse(null);
                }
            }
            byte[] response = Jade15_1_5ResponseCodec.encode(serverLevel(player).registryAccess(),
                    Jade15_1_5ResponseCodec.blockData(pos,
                            BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), givenName));
            sendData(bukkitPlayer, response);
        } catch (Exception e) {
            logRejected("block", bukkitPlayer, e);
        }
    }

    private void handleEntity(Player bukkitPlayer, byte[] bytes) {
        if (!admit(bukkitPlayer, bytes, true)) return;
        try {
            ServerPlayer player = ((CraftPlayer) bukkitPlayer).getHandle();
            var request = Jade15_1_5EntityRequestCodec.decode(bytes, serverLevel(player).registryAccess());
            Entity entity = serverLevel(player).getEntity(request.entityId());
            if (!canReadEntity(entity)) return;
            if (request.partIndex() >= 0) {
                if (!(entity instanceof EnderDragon dragon)
                        || request.partIndex() >= dragon.getSubEntities().length) return;
                // Jade 15.1.5 resolves dragon parts to the parent before provider invocation/response.
            }
            boolean loaded = serverLevel(player).hasChunkAt(entity.blockPosition());
            boolean targetable = entity != player && canBeTarget(entity, player);
            if (!LegacyRequestPolicy.canReadEntity(entity.distanceToSqr(player), player.entityInteractionRange(),
                    loaded, entity.isRemoved(), targetable)) return;
            Integer growingTime = null;
            if (entity instanceof AgeableMob ageable && ageable.getAge() < 0
                    && ageable.getAge() != Integer.MIN_VALUE) {
                growingTime = -ageable.getAge();
            } else {
                int left = tadpoleTicksLeft(entity);
                if (left > 0) growingTime = left;
            }
            Tag mobEffects = null;
            if (entity instanceof LivingEntity living) {
                List<MobEffectInstance> visible = living.getActiveEffects().stream()
                        .filter(MobEffectInstance::isVisible).toList();
                if (!visible.isEmpty()) {
                    mobEffects = MobEffectInstance.CODEC.listOf().encodeStart(
                            RegistryOps.create(NbtOps.INSTANCE, serverLevel(player).registryAccess()), visible)
                            .result().orElse(null);
                }
            }
            byte[] response = Jade15_1_5ResponseCodec.encode(serverLevel(player).registryAccess(),
                    Jade15_1_5ResponseCodec.entityData(entity.getId(), growingTime, mobEffects));
            sendData(bukkitPlayer, response);
        } catch (Exception e) {
            logRejected("entity", bukkitPlayer, e);
        }
    }

    private void sendData(Player player, byte[] payload) {
        player.sendPluginMessage(plugin, RECEIVE_DATA, payload);
    }

    /**
     * Null/removed entities and cross-region entity reads are refused before any
     * entity field access (region ownership is a Folia structural constraint).
     */
    private static boolean canReadEntity(Entity entity) {
        return entity != null && !entity.isRemoved()
                && Bukkit.isOwnedByCurrentRegion(entity.getBukkitEntity());
    }

    /** Mirrors the server-side visibility gate before exposing entity tooltip data. */
    private static boolean canBeTarget(Entity target, ServerPlayer player) {
        boolean invisible = target.isInvisibleTo(player);
        boolean living = target instanceof LivingEntity;
        boolean hasArmor = invisible && living && hasArmor((LivingEntity) target);
        return LegacyRequestPolicy.isTargetVisible(
                target.isRemoved(), target.isSpectator(), target == player.getVehicle(),
                target instanceof EnderDragon && !target.isPickable(), invisible, living, hasArmor);
    }

    private static boolean hasArmor(LivingEntity living) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.isArmor() && living.hasItemInSlot(slot)) {
                return true;
            }
        }
        return false;
    }

    private static int tadpoleTicksLeft(Entity entity) {
        if (entity == null || !"net.minecraft.world.entity.animal.frog.Tadpole".equals(
                entity.getClass().getName()) || TADPOLE_GROWTH_METHOD == null) return -1;
        try {
            return ((Number) TADPOLE_GROWTH_METHOD.invoke(entity)).intValue();
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return -1;
        }
    }

    private static Method findTadpoleGrowthMethod() {
        try {
            Method method = Class.forName("net.minecraft.world.entity.animal.frog.Tadpole")
                    .getDeclaredMethod("getTicksLeftUntilAdult");
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    private void logRejected(String kind, Player player, Exception error) {
        if (plugin != null) plugin.getLogger().log(Level.FINE,
                "Rejected malformed Jade 15.1.5 " + kind + " request from " + player.getName(), error);
    }
}
