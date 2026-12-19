package com.darkspirit69.jadebridge.adapter.mc1_21_9;

import com.darkspirit69.jadebridge.adapter.mc1_21_9.protocol.Jade20BlockRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_9.protocol.Jade20BlockResponseCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_9.protocol.Jade20EntityRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_9.protocol.Jade20EntityResponseCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_9.protocol.LegacyEntityProviderPolicy;
import com.darkspirit69.jadebridge.adapter.mc1_21_9.protocol.LegacyHandshakeRegistry;
import com.darkspirit69.jadebridge.adapter.mc1_21_9.protocol.LegacyRequestPolicy;
import com.darkspirit69.jadebridge.legacy.Jade20ServerHandshakeCodec;
import com.darkspirit69.jadebridge.universal.JadeAdapter;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Nameable;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.frog.Tadpole;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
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

/** Paper 1.21.9 adapter for Jade 20.1.0 legacy server_handshake and request channels. */
public class Paper1219Adapter implements JadeAdapter, Listener, PluginMessageListener {
    /** Paper/Jade version label for log lines; the 1.21.10 subclass overrides it. */
    protected String adapterLabel() {
        return "Paper 1.21.9 Jade 20.1.0";
    }

    /** Jade version label for log lines; the 1.21.10 subclass overrides it. */
    protected String jadeVersionLabel() {
        return "20.1.0";
    }

    private static final String SERVER_HANDSHAKE = LegacyHandshakeRegistry.SERVER_HANDSHAKE_CHANNEL;
    private static final String REQUEST_BLOCK = "jade:request_block";
    private static final String REQUEST_ENTITY = "jade:request_entity";
    private static final String RECEIVE_DATA = "jade:receive_data";
    private static final List<String> BLOCK_PROVIDERS = List.of(Jade20BlockResponseCodec.OBJECT_NAME_PROVIDER_ID);
    private static final List<String> ENTITY_PROVIDERS = List.of(
            Jade20EntityResponseCodec.MOB_GROWTH_PROVIDER_ID,
            Jade20EntityResponseCodec.STATUS_EFFECTS_PROVIDER_ID);

    private final LegacyHandshakeRegistry handshakes = new LegacyHandshakeRegistry();
    private final LegacyRequestPolicy requestPolicy = new LegacyRequestPolicy();
    private JavaPlugin plugin;

    @Override
    public void enable(JavaPlugin plugin) {
        this.plugin = plugin;
        Messenger messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, SERVER_HANDSHAKE);
        messenger.registerOutgoingPluginChannel(plugin, RECEIVE_DATA);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_BLOCK, this);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_ENTITY, this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (Player player : Bukkit.getOnlinePlayers()) {
            sendServerHandshakeIfReady(player);
        }
        plugin.getLogger().info(adapterLabel() + " adapter registered; block object_name and entity mob_growth/potion_effects enabled.");
    }

    @Override
    public void disable() {
        JavaPlugin active = plugin;
        if (active == null) {
            return;
        }
        Messenger messenger = Bukkit.getMessenger();
        messenger.unregisterIncomingPluginChannel(active, REQUEST_BLOCK, this);
        messenger.unregisterIncomingPluginChannel(active, REQUEST_ENTITY, this);
        messenger.unregisterOutgoingPluginChannel(active, SERVER_HANDSHAKE);
        messenger.unregisterOutgoingPluginChannel(active, RECEIVE_DATA);
        org.bukkit.event.HandlerList.unregisterAll(this);
        handshakes.clear();
        requestPolicy.clear();
        plugin = null;
        active.getLogger().info(adapterLabel() + " adapter stopped; channels and listeners unregistered.");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        sendServerHandshakeIfReady(event.getPlayer());
    }

    @EventHandler
    public void onChannelRegistered(PlayerRegisterChannelEvent event) {
        Player player = event.getPlayer();
        if (plugin != null && handshakes.onChannelRegistered(player.getUniqueId(), event.getChannel())) {
            sendServerHandshake(player);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        handshakes.onQuit(event.getPlayer().getUniqueId());
        requestPolicy.onQuit(event.getPlayer().getUniqueId());
    }

    private void sendServerHandshakeIfReady(Player player) {
        if (plugin == null || !handshakes.onJoin(player.getUniqueId(),
                player.getListeningPluginChannels().contains(SERVER_HANDSHAKE))) {
            return;
        }
        sendServerHandshake(player);
    }

    private void sendServerHandshake(Player player) {
        Jade20ServerHandshakeCodec.ServerHandshake ping = new Jade20ServerHandshakeCodec.ServerHandshake(
                Map.of(), List.of(), BLOCK_PROVIDERS, ENTITY_PROVIDERS);
        player.sendPluginMessage(plugin, SERVER_HANDSHAKE, Jade20ServerHandshakeCodec.encode(ping));
        plugin.getLogger().info("Sent Jade " + jadeVersionLabel() + " server_handshake to " + player.getName());
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] bytes) {
        JavaPlugin active = plugin;
        if (active == null || (!REQUEST_BLOCK.equals(channel) && !REQUEST_ENTITY.equals(channel))) {
            return;
        }
        byte[] payload = bytes.clone();
        Runnable work = REQUEST_BLOCK.equals(channel)
                ? () -> handleBlockRequest(player, payload)
                : () -> handleEntityRequest(player, payload);
        if (Bukkit.isPrimaryThread()) {
            work.run();
        } else {
            Bukkit.getScheduler().runTask(active, work);
        }
    }

    private void handleBlockRequest(Player player, byte[] bytes) {
        UUID playerId = player.getUniqueId();
        if (plugin == null || !requestPolicy.admit(playerId, bytes.length,
                handshakes.isHandshaken(playerId),
                player.getListeningPluginChannels().contains(RECEIVE_DATA), System.currentTimeMillis())) {
            return;
        }
        try {
            ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
            Jade20BlockRequestCodec.Request request = Jade20BlockRequestCodec.decode(
                    bytes, serverLevel(serverPlayer).registryAccess());
            respondWithBlockData(serverPlayer, request);
        } catch (Exception e) {
            logRejected("block", player, e);
        }
    }

    private void respondWithBlockData(ServerPlayer player, Jade20BlockRequestCodec.Request request) {
        BlockPos pos = request.hit().getBlockPos();
        boolean loaded = serverLevel(player).hasChunkAt(pos);
        if (!LegacyRequestPolicy.canReadBlock(pos.distToCenterSqr(player.position()),
                player.blockInteractionRange(), loaded)) {
            return;
        }
        BlockState state = serverLevel(player).getBlockState(pos);
        if (state.isAir()) {
            return;
        }

        byte[] encodedObjectName = null;
        BlockEntity blockEntity = serverLevel(player).getBlockEntity(pos);
        if (blockEntity instanceof Nameable nameable
                && request.providerIndices().contains(Jade20BlockRequestCodec.OBJECT_NAME_PROVIDER_INDEX)) {
            // Jade's server object-name provider streams the server-authoritative display component.
            net.minecraft.network.chat.Component component = null;
            if (nameable instanceof ChestBlockEntity && state.getBlock() instanceof ChestBlock) {
                MenuProvider menu = state.getMenuProvider(serverLevel(player), pos);
                if (menu != null) {
                    component = menu.getDisplayName();
                }
            } else if (nameable.hasCustomName()) {
                component = nameable.getDisplayName();
            }
            if (component != null) {
                RegistryFriendlyByteBuf componentBuf = new RegistryFriendlyByteBuf(
                        Unpooled.buffer(), serverLevel(player).registryAccess());
                try {
                    net.minecraft.network.chat.ComponentSerialization.STREAM_CODEC.encode(componentBuf, component);
                    encodedObjectName = new byte[componentBuf.readableBytes()];
                    componentBuf.readBytes(encodedObjectName);
                } finally {
                    componentBuf.release();
                }
            }
        }

        byte[] response = Jade20BlockResponseCodec.encode(serverLevel(player).registryAccess(), pos,
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), encodedObjectName);
        player.getBukkitEntity().sendPluginMessage(plugin, RECEIVE_DATA, response);
    }

    private void handleEntityRequest(Player player, byte[] bytes) {
        UUID playerId = player.getUniqueId();
        if (plugin == null || !requestPolicy.admitEntity(playerId, bytes.length,
                handshakes.isHandshaken(playerId),
                player.getListeningPluginChannels().contains(RECEIVE_DATA), System.currentTimeMillis())) {
            return;
        }
        try {
            ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
            Jade20EntityRequestCodec.Request request = Jade20EntityRequestCodec.decode(
                    bytes, serverLevel(serverPlayer).registryAccess());
            Entity target = serverLevel(serverPlayer).getEntity(request.entityId());
            if (target == null) {
                return;
            }
            boolean targetable = target != serverPlayer && canBeTarget(target, serverPlayer);
            boolean loaded = serverLevel(serverPlayer).hasChunkAt(target.blockPosition());
            if (!LegacyRequestPolicy.canReadEntity(serverPlayer.distanceToSqr(target),
                    serverPlayer.entityInteractionRange(), loaded, target.isRemoved(), targetable)) {
                return;
            }

            Integer growthTicks = null;
            List<MobEffectInstance> visibleEffects = List.of();
            if (request.providerIndices().contains(Jade20EntityRequestCodec.MOB_GROWTH_PROVIDER_INDEX)) {
                if (target instanceof AgeableMob ageable) {
                    growthTicks = LegacyEntityProviderPolicy.mobGrowthTicksFromAge(ageable.getAge());
                } else if (target instanceof Tadpole tadpole) {
                    growthTicks = LegacyEntityProviderPolicy.mobGrowthTicksFromTadpole(
                            LegacyEntityProviderPolicy.tadpoleTicksLeft(tadpole));
                }
            }
            if (request.providerIndices().contains(Jade20EntityRequestCodec.STATUS_EFFECTS_PROVIDER_INDEX)
                    && target instanceof LivingEntity living) {
                visibleEffects = living.getActiveEffects().stream().filter(MobEffectInstance::isVisible).toList();
            }
            RegistryAccess registryAccess = serverLevel(serverPlayer).registryAccess();
            byte[] response = Jade20EntityResponseCodec.encode(registryAccess, target.getId(), growthTicks, visibleEffects);
            serverPlayer.getBukkitEntity().sendPluginMessage(plugin, RECEIVE_DATA, response);
        } catch (Exception e) {
            logRejected("entity", player, e);
        }
    }

    private void logRejected(String kind, Player player, Exception e) {
        JavaPlugin active = plugin;
        if (active != null) {
            active.getLogger().log(Level.FINE,
                    "Rejected malformed Jade " + jadeVersionLabel() + " " + kind + " request from " + player.getName(), e);
        }
    }

    private static ServerLevel serverLevel(ServerPlayer player) {
        return (ServerLevel) player.level();
    }

    private static boolean canBeTarget(Entity target, ServerPlayer player) {
        if (target.isRemoved() || target.isSpectator() || target == player.getVehicle()) {
            return false;
        }
        if (target instanceof EnderDragon && !target.isPickable()) {
            return false;
        }
        if (!(target instanceof LivingEntity living)) {
            return !target.isInvisibleTo(player);
        }
        if (!target.isInvisibleTo(player)) {
            return true;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.isArmor() && living.hasItemInSlot(slot)) {
                return true;
            }
        }
        return false;
    }
}
