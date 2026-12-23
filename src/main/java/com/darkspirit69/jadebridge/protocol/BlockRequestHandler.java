package com.darkspirit69.jadebridge.protocol;

import com.darkspirit69.jadebridge.JadeProtocol;
import com.darkspirit69.jadebridge.Settings;
import com.darkspirit69.jadebridge.provider.BlockContext;
import com.darkspirit69.jadebridge.provider.BlockDataProvider;
import com.darkspirit69.jadebridge.provider.ProviderRegistry;
import com.darkspirit69.jadebridge.session.JadeSession;
import com.darkspirit69.jadebridge.session.SessionManager;
import com.darkspirit69.jadebridge.util.ReachCheck;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Handles {@code jade:request_block}. Every payload is treated as untrusted: it must
 * come from a handshaked session, pass the rate limit, decode cleanly and point at a
 * loaded block within the player's reach.
 */
public final class BlockRequestHandler {

    private final Plugin plugin;
    private final Settings settings;
    private final ProviderRegistry providers;
    private final SessionManager sessions;
    private final ReachCheck reach;
    private final Set<Object> failedProviders = ConcurrentHashMap.newKeySet();

    public BlockRequestHandler(
            Plugin plugin,
            Settings settings,
            ProviderRegistry providers,
            SessionManager sessions,
            ReachCheck reach) {
        this.plugin = plugin;
        this.settings = settings;
        this.providers = providers;
        this.sessions = sessions;
        this.reach = reach;
    }

    public void handle(Player player, byte[] bytes) {
        if (bytes.length == 0 || bytes.length > JadeProtocol.MAX_INCOMING_SIZE) {
            com.darkspirit69.jadebridge.universal.StageLog.failure(plugin, "request REJECTED",
                    "kind=block, player=" + player.getName() + ", reason=invalid size "
                            + bytes.length + " (allowed 1.." + JadeProtocol.MAX_INCOMING_SIZE + ")", null);
            return;
        }
        JadeSession session = sessions.get(player.getUniqueId());
        if (session == null || !session.tryAcquireBlockRequest(System.currentTimeMillis())) {
            sessions.countRejected();
            // Always-on (C10 Part 1): an invisible drop must name itself.
            com.darkspirit69.jadebridge.universal.StageLog.failure(plugin, "request REJECTED",
                    "kind=block, player=" + player.getName()
                            + ", reason=no session or rate limited", null);
            return;
        }

        ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(
                Unpooled.wrappedBuffer(bytes),
                serverPlayer.level().registryAccess());
        try {
            BlockRequest request = BlockRequest.decode(buf, providers::blockProvider);
            if (buf.readableBytes() != 0) {
                throw new IllegalArgumentException("Trailing bytes in request");
            }
            sessions.countBlockRequest();
            if (settings.isDebug()) {
                plugin.getLogger().info("Served Jade block data request from " + player.getName());
            }
            com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, settings.isDebug(),
                    "request served",
                    "kind=block, player=" + player.getName() + ", request bytes=" + bytes.length);
            respond(serverPlayer, request);
        } catch (Throwable e) {
            sessions.countRejected();
            // Always-on with the full throwable — never only its message
            // (C10 Part 1: the live-vs-CI gap must not be silent).
            com.darkspirit69.jadebridge.universal.StageLog.failure(plugin, "request REJECTED",
                    "kind=block, player=" + player.getName() + ", malformed request", e);
            if (settings.isDebug()) {
                plugin.getLogger().log(Level.WARNING, "Dropped malformed block request from " + player.getName(), e);
            }
            sendWireError(serverPlayer, "block: " + e);
        } finally {
            buf.release();
        }
    }

    /**
     * Surfaces a dropped request's cause to the wire client — CI job logs are
     * not always retrievable, so the failure must name itself over the wire.
     */
    private void sendWireError(ServerPlayer player, String detail) {
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, settings.isDebug(),
                "request wire_error", "kind=block, player=" + player.getName()
                        + ", payload=" + detail);
        try {
            CompoundTag error = new CompoundTag();
            error.putString("jade:wire_error", detail);
            ReceiveData.send(player.getBukkitEntity(), plugin, error);
        } catch (Exception sendFailure) {
            plugin.getLogger().log(Level.FINE, "wire error diagnostic could not be sent", sendFailure);
        }
    }

    private void respond(ServerPlayer player, BlockRequest request) {
        CompoundTag tag = request.data();
        BlockPos pos = request.hit().getBlockPos();
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());

        boolean outOfReach = reach.isOutOfReach(player, pos, player.blockInteractionRange());
        boolean regionOwned = Bukkit.isOwnedByCurrentRegion(
                player.level().getWorld(), pos.getX() >> 4, pos.getZ() >> 4, 1);
        boolean loaded = player.level().isLoaded(pos);
        if (settings.isDebug()) {
            plugin.getLogger().info("Block request gates for " + pos.toShortString()
                    + ": outOfReach=" + outOfReach
                    + " regionOwned=" + regionOwned
                    + " loaded=" + loaded
                    + " requestedProviders=" + request.providers().size());
        }
        if (outOfReach || !regionOwned || !loaded) {
            ReceiveData.send(player.getBukkitEntity(), plugin, tag);
            return;
        }

        BlockState state = player.level().getBlockState(pos);
        BlockEntity blockEntity = state.hasBlockEntity() ? player.level().getBlockEntity(pos) : null;
        RegistryFriendlyByteBuf scratch = new RegistryFriendlyByteBuf(
                Unpooled.buffer(),
                player.level().registryAccess());
        try {
            BlockContext context = new BlockContext(
                    player,
                    request.hit(),
                    state,
                    blockEntity,
                    request.showDetails(),
                    tag,
                    scratch,
                    providers.runtime());
            List<BlockDataProvider> applicable = providers.providersFor(
                    state.getBlock().getClass(),
                    blockEntity != null ? blockEntity.getClass() : null);
            if (settings.isDebug()) {
                plugin.getLogger().info("Block request applicable providers="
                        + applicable.size()
                        + " for " + state.getBlock().getClass().getSimpleName()
                        + " requested=" + request.providers().stream()
                                .map(p -> p.id().toString())
                                .toList());
            }
            for (BlockDataProvider provider : applicable) {
                if (!request.providers().contains(provider)) {
                    continue;
                }
                try {
                    provider.appendServerData(context);
                } catch (Exception e) {
                    logProviderError(provider, e);
                }
            }
            if (settings.isDebug()) {
                plugin.getLogger().info("Block request response keys=" + tag.keySet());
            }
        } finally {
            scratch.release();
        }
        ReceiveData.send(player.getBukkitEntity(), plugin, tag);
    }

    private void logProviderError(BlockDataProvider provider, Exception e) {
        if (failedProviders.add(provider)) {
            plugin.getLogger().log(Level.WARNING, "Block data provider " + provider.id() + " failed; further errors suppressed", e);
        } else if (settings.isDebug()) {
            plugin.getLogger().log(Level.WARNING, "Block data provider " + provider.id() + " failed again", e);
        }
    }
}
