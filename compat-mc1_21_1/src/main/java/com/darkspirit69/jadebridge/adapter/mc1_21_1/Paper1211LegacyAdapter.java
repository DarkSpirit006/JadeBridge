package com.darkspirit69.jadebridge.adapter.mc1_21_1;

import com.darkspirit69.jadebridge.legacy.Jade15ServerPingCodec;
import com.darkspirit69.jadebridge.universal.JadeAdapter;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Nameable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.PluginMessageListener;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.Messenger;

/**
 * Experimental Paper 1.21.1 / Java 21 adapter. Intentionally not selected or merged
 * into the universal artifact until runtime mappings and Jade client behavior are tested.
 * Implements Jade 15.11.1 server_ping_v1 and the core jade:object_name block-data path.
 */
public final class Paper1211LegacyAdapter implements JadeAdapter, Listener, PluginMessageListener {
    private static final String SERVER_PING = "jade:server_ping_v1";
    private static final String REQUEST_BLOCK = "jade:request_block";
    private static final String RECEIVE_DATA = "jade:receive_data";
    private static final String OBJECT_NAME_PROVIDER = "jade:object_name";
    private static final int OBJECT_NAME_PROVIDER_INDEX = 0;
    private static final int MAX_PACKET_BYTES = 32 * 1024;
    private static final int MAX_REQUESTED_PROVIDERS = 256;
    private static final int REQUESTS_PER_SECOND = 20;

    private final Set<UUID> handshaken = ConcurrentHashMap.newKeySet();
    private final Map<UUID, RequestWindow> requestWindows = new ConcurrentHashMap<>();
    private JavaPlugin plugin;

    @Override
    public void enable(JavaPlugin plugin) {
        this.plugin = plugin;
        Messenger messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, SERVER_PING);
        messenger.registerOutgoingPluginChannel(plugin, RECEIVE_DATA);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_BLOCK, this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (Player player : Bukkit.getOnlinePlayers()) {
            sendServerPingIfRegistered(player);
        }
        plugin.getLogger().warning("Paper 1.21.1 legacy adapter is compiled but must remain selector-disabled until runtime verification.");
    }

    @Override
    public void disable() {
        JavaPlugin active = plugin;
        if (active == null) {
            return;
        }
        Bukkit.getMessenger().unregisterIncomingPluginChannel(active, REQUEST_BLOCK, this);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(active, SERVER_PING);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(active, RECEIVE_DATA);
        org.bukkit.event.HandlerList.unregisterAll(this);
        handshaken.clear();
        requestWindows.clear();
        plugin = null;
        active.getLogger().info("Paper 1.21.1 legacy adapter stopped.");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        sendServerPingIfRegistered(event.getPlayer());
    }

    @EventHandler
    public void onChannelRegistered(PlayerRegisterChannelEvent event) {
        if (SERVER_PING.equals(event.getChannel())) {
            sendServerPingIfRegistered(event.getPlayer());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        handshaken.remove(event.getPlayer().getUniqueId());
        requestWindows.remove(event.getPlayer().getUniqueId());
    }

    private void sendServerPingIfRegistered(Player player) {
        if (plugin == null || !player.getListeningPluginChannels().contains(SERVER_PING)) {
            return;
        }
        byte[] ping = Jade15ServerPingCodec.encode(new Jade15ServerPingCodec.ServerPing(
                "", List.of(), List.of(OBJECT_NAME_PROVIDER), List.of()));
        player.sendPluginMessage(plugin, SERVER_PING, ping);
        handshaken.add(player.getUniqueId());
        plugin.getLogger().info("Sent Jade 15.11.1 server_ping_v1 to " + player.getName());
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] bytes) {
        if (!REQUEST_BLOCK.equals(channel) || plugin == null) {
            return;
        }
        if (!Bukkit.isPrimaryThread()) {
            byte[] copy = bytes.clone();
            Bukkit.getScheduler().runTask(plugin, () -> handleBlockRequest(player, copy));
            return;
        }
        handleBlockRequest(player, bytes);
    }

    private void handleBlockRequest(Player player, byte[] bytes) {
        if (plugin == null || bytes.length == 0 || bytes.length > MAX_PACKET_BYTES
                || !handshaken.contains(player.getUniqueId())
                || !player.getListeningPluginChannels().contains(RECEIVE_DATA)
                || !withinRateLimit(player.getUniqueId())) {
            return;
        }

        ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
        RegistryFriendlyByteBuf input = new RegistryFriendlyByteBuf(
                Unpooled.wrappedBuffer(bytes), serverPlayer.serverLevel().registryAccess());
        try {
            boolean showDetails = input.readBoolean();
            BlockHitResult hit = FriendlyByteBuf.readBlockHitResult(input);
            int clientStateId = input.readVarInt();
            if (clientStateId < 0 || Block.BLOCK_STATE_REGISTRY.byId(clientStateId) == null) {
                throw new IllegalArgumentException("Invalid 1.21.1 block-state registry id: " + clientStateId);
            }
            ItemStack fakeBlock = ItemStack.OPTIONAL_STREAM_CODEC.decode(input);
            int providerCount = input.readVarInt();
            if (providerCount < 0 || providerCount > MAX_REQUESTED_PROVIDERS) {
                throw new IllegalArgumentException("Invalid Jade provider count: " + providerCount);
            }
            List<Integer> providerIndices = new ArrayList<>(providerCount);
            for (int index = 0; index < providerCount; index++) {
                int providerIndex = input.readVarInt();
                if (providerIndex != OBJECT_NAME_PROVIDER_INDEX) {
                    throw new IllegalArgumentException("Unknown block provider index: " + providerIndex);
                }
                providerIndices.add(providerIndex);
            }
            if (input.isReadable()) {
                throw new IllegalArgumentException("Trailing bytes in Jade request_block payload");
            }
            respondWithBlockData(serverPlayer, hit, showDetails, fakeBlock, providerIndices);
        } catch (Exception e) {
            plugin.getLogger().log(Level.FINE, "Rejected malformed Jade 1.21.1 block request from "
                    + player.getName(), e);
        } finally {
            input.release();
        }
    }

    private void respondWithBlockData(
            ServerPlayer player,
            BlockHitResult hit,
            boolean showDetails,
            ItemStack fakeBlock,
            List<Integer> providerIndices) {
        // The exact Jade 15.11.1 SyncData includes showDetails and fakeBlock. The response
        // location and provider value are based on authoritative server state, never those
        // client-controlled fields.
        BlockPos pos = hit.getBlockPos();
        double maxDistance = player.blockInteractionRange() + 21.0;
        if (pos.distToCenterSqr(player.position()) > maxDistance * maxDistance
                || !player.serverLevel().hasChunkAt(pos)) {
            return;
        }
        BlockState state = player.serverLevel().getBlockState(pos);
        if (state.isAir()) {
            return;
        }

        CompoundTag data = new CompoundTag();
        data.putInt("x", pos.getX());
        data.putInt("y", pos.getY());
        data.putInt("z", pos.getZ());
        data.putString("BlockId", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());

        BlockEntity blockEntity = player.serverLevel().getBlockEntity(pos);
        if (blockEntity instanceof Nameable nameable && nameable.hasCustomName()
                && providerIndices.contains(OBJECT_NAME_PROVIDER_INDEX)) {
            RegistryFriendlyByteBuf componentBuf = new RegistryFriendlyByteBuf(
                    Unpooled.buffer(), player.serverLevel().registryAccess());
            try {
                ComponentSerialization.STREAM_CODEC.encode(componentBuf, nameable.getDisplayName());
                byte[] encodedComponent = new byte[componentBuf.readableBytes()];
                componentBuf.readBytes(encodedComponent);
                data.put(OBJECT_NAME_PROVIDER, new ByteArrayTag(encodedComponent));
            } finally {
                componentBuf.release();
            }
        }

        RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(
                Unpooled.buffer(), player.serverLevel().registryAccess());
        try {
            ByteBufCodecs.COMPOUND_TAG.encode(output, data);
            byte[] payload = new byte[output.readableBytes()];
            output.readBytes(payload);
            player.getBukkitEntity().sendPluginMessage(plugin, RECEIVE_DATA, payload);
        } finally {
            output.release();
        }
    }

    private boolean withinRateLimit(UUID playerId) {
        long now = System.currentTimeMillis();
        RequestWindow window = requestWindows.computeIfAbsent(playerId, ignored -> new RequestWindow());
        synchronized (window) {
            if (now - window.startMillis >= 1_000L) {
                window.startMillis = now;
                window.requests = 0;
            }
            return ++window.requests <= REQUESTS_PER_SECOND;
        }
    }

    private static final class RequestWindow {
        private long startMillis = System.currentTimeMillis();
        private int requests;
    }
}
