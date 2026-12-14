package com.darkspirit69.jadebridge.adapter.mc1_21_0;

import com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol.Jade15_1_5BlockRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol.Jade15_1_5EntityRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol.LegacyHandshakeRegistry;
import com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol.LegacyRequestPolicy;
import com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol.Jade15_1_5ShearableBlockCollector;
import com.darkspirit69.jadebridge.legacy.Jade15_1_5ServerPingCodec;
import com.darkspirit69.jadebridge.universal.JadeAdapter;
import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import io.netty.buffer.Unpooled;
import java.util.Collection;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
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
    private static final String SERVER_PING = LegacyHandshakeRegistry.SERVER_PING_CHANNEL;
    private static final String REQUEST_BLOCK = "jade:request_block";
    private static final String REQUEST_ENTITY = "jade:request_entity";
    private static final String RECEIVE_DATA = "jade:receive_data";
    private static final Method TADPOLE_GROWTH_METHOD = findTadpoleGrowthMethod();

    private final LegacyHandshakeRegistry handshakes = new LegacyHandshakeRegistry();
    private final LegacyRequestPolicy requestPolicy = new LegacyRequestPolicy();
    private volatile List<Integer> shearableBlockRegistryIds;
    private JavaPlugin plugin;

    @Override
    public void enable(JavaPlugin plugin) {
        this.plugin = plugin;
        Messenger messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, SERVER_PING);
        messenger.registerOutgoingPluginChannel(plugin, RECEIVE_DATA);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_BLOCK, this);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_ENTITY, this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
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

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        sendPingIfReady(event.getPlayer());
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
        if (SERVER_PING.equals(event.getChannel())) sendPingIfReady(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        handshakes.onQuit(id);
        requestPolicy.onQuit(id);
    }

    private void sendPingIfReady(Player player) {
        if (plugin == null || !handshakes.onChannelRegistered(
                player.getUniqueId(), SERVER_PING, player.getListeningPluginChannels().contains(SERVER_PING))) {
            return;
        }
        ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
        byte[] ping = Jade15_1_5ServerPingCodec.encode(new Jade15_1_5ServerPingCodec.ServerPing(
                "", shearableBlockIds(((CraftServer) Bukkit.getServer()).getServer())));
        player.sendPluginMessage(plugin, SERVER_PING, ping);
        plugin.getLogger().info("Sent Jade 15.1.5 server_ping_v1 to " + player.getName());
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
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else {
            Bukkit.getScheduler().runTask(active, task);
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
            var request = Jade15_1_5BlockRequestCodec.decode(bytes, player.serverLevel().registryAccess());
            BlockPos pos = request.hit().getBlockPos();
            boolean loaded = player.serverLevel().hasChunkAt(pos);
            if (!LegacyRequestPolicy.canReadBlock(pos.distToCenterSqr(player.position()),
                    player.blockInteractionRange(), loaded)) return;
            BlockState state = player.serverLevel().getBlockState(pos);
            if (state.isAir()) return;
            CompoundTag data = new CompoundTag();
            data.putInt("x", pos.getX());
            data.putInt("y", pos.getY());
            data.putInt("z", pos.getZ());
            data.putString("BlockId", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            BlockEntity blockEntity = player.serverLevel().getBlockEntity(pos);
            if (blockEntity instanceof Nameable nameable) {
                Component name = null;
                if (blockEntity instanceof ChestBlockEntity && state.getBlock() instanceof ChestBlock) {
                    MenuProvider menu = state.getMenuProvider(player.serverLevel(), pos);
                    if (menu != null) name = menu.getDisplayName();
                } else if (nameable.hasCustomName()) {
                    name = nameable.getDisplayName();
                }
                if (name != null) ComponentSerialization.CODEC.encodeStart(
                        RegistryOps.create(NbtOps.INSTANCE, player.serverLevel().registryAccess()), name)
                        .result().ifPresent(encoded -> data.put("given_name", encoded));
            }
            sendData(bukkitPlayer, data);
        } catch (Exception e) {
            logRejected("block", bukkitPlayer, e);
        }
    }

    private void handleEntity(Player bukkitPlayer, byte[] bytes) {
        if (!admit(bukkitPlayer, bytes, true)) return;
        try {
            ServerPlayer player = ((CraftPlayer) bukkitPlayer).getHandle();
            var request = Jade15_1_5EntityRequestCodec.decode(bytes, player.serverLevel().registryAccess());
            Entity entity = player.serverLevel().getEntity(request.entityId());
            if (entity == null || entity.isRemoved()) return;
            if (request.partIndex() >= 0) {
                if (!(entity instanceof EnderDragon dragon)
                        || request.partIndex() >= dragon.getSubEntities().length) return;
                // Jade 15.1.5 resolves dragon parts to the parent before provider invocation/response.
            }
            boolean loaded = player.serverLevel().hasChunkAt(entity.blockPosition());
            boolean targetable = entity != player && canBeTarget(entity, player);
            if (!LegacyRequestPolicy.canReadEntity(entity.distanceToSqr(player), player.entityInteractionRange(),
                    loaded, entity.isRemoved(), targetable)) return;
            CompoundTag data = new CompoundTag();
            data.putInt("EntityId", entity.getId());
            if (entity instanceof AgeableMob ageable && ageable.getAge() < 0
                    && ageable.getAge() != Integer.MIN_VALUE) {
                data.putInt("GrowingTime", -ageable.getAge());
            } else {
                int left = tadpoleTicksLeft(entity);
                if (left > 0) data.putInt("GrowingTime", left);
            }
            if (entity instanceof LivingEntity living) {
                Collection<MobEffectInstance> effects = living.getActiveEffects();
                List<MobEffectInstance> visible = effects.stream().filter(MobEffectInstance::isVisible).toList();
                if (!visible.isEmpty()) MobEffectInstance.CODEC.listOf().encodeStart(
                        RegistryOps.create(NbtOps.INSTANCE, player.serverLevel().registryAccess()), visible)
                        .result().ifPresent(encoded -> data.put("mob_effects", encoded));
            }
            sendData(bukkitPlayer, data);
        } catch (Exception e) {
            logRejected("entity", bukkitPlayer, e);
        }
    }

    private void sendData(Player player, CompoundTag data) {
        RegistryFriendlyByteBuf out = new RegistryFriendlyByteBuf(Unpooled.buffer(),
                ((CraftPlayer) player).getHandle().serverLevel().registryAccess());
        try {
            net.minecraft.network.codec.ByteBufCodecs.COMPOUND_TAG.encode(out, data);
            byte[] payload = new byte[out.readableBytes()];
            out.readBytes(payload);
            player.sendPluginMessage(plugin, RECEIVE_DATA, payload);
        } finally {
            out.release();
        }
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
