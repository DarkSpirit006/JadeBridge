package com.darkspirit69.jadebridge.adapter.mc1_21_6;

import com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol.Jade19BlockRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol.Jade19BlockResponseCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol.Jade19EntityRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol.Jade19EntityResponseCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol.LegacyEntityProviderPolicy;
import com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol.LegacyHandshakeRegistry;
import com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol.LegacyRequestPolicy;
import com.darkspirit69.jadebridge.legacy.Jade19ServerHandshakeCodec;
import com.darkspirit69.jadebridge.legacy.LegacyPluginMessageRouter;
import com.darkspirit69.jadebridge.universal.JadeAdapter;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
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
import net.minecraft.world.phys.BlockHitResult;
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

/**
 * Paper 1.21.6 adapter for Jade 19.0.1 legacy server_handshake and request channels.
 * This class is the shared implementation behind the 1.21.4-1.21.11 adapters: the
 * per-version subclasses keep only their version labels and the era-specific codec
 * hooks (block/entity request decoding, block response encoding, redstone signals).
 * The Jade 17-21 handshake codecs are byte-identical on the wire (one shared core),
 * so the handshake send stays here for every handshake-era subclass.
 */
public class Paper1216Adapter implements JadeAdapter, Listener, PluginMessageListener {
    /** Paper/Jade version label for log lines; the 1.21.7 subclass overrides it. */
    protected String adapterLabel() {
        return "Paper 1.21.6 Jade 19.0.1";
    }

    /** Jade version label for log lines; the 1.21.7 subclass overrides it. */
    protected String jadeVersionLabel() {
        return "19.0.1";
    }

    protected static final String SERVER_HANDSHAKE = LegacyHandshakeRegistry.SERVER_HANDSHAKE_CHANNEL;
    protected static final String REQUEST_BLOCK = "jade:request_block";
    protected static final String REQUEST_ENTITY = "jade:request_entity";
    protected static final String RECEIVE_DATA = "jade:receive_data";

    protected final LegacyHandshakeRegistry handshakes = new LegacyHandshakeRegistry();
    protected final LegacyRequestPolicy requestPolicy = new LegacyRequestPolicy();
    protected JavaPlugin plugin;

    /** Block provider ids advertised in the server handshake (wire-pinned values). */
    protected List<String> blockProviderIds() {
        return List.of(Jade19BlockResponseCodec.OBJECT_NAME_PROVIDER_ID);
    }

    /** Entity provider ids advertised in the server handshake (wire-pinned values). */
    protected List<String> entityProviderIds() {
        return List.of(
                Jade19EntityResponseCodec.MOB_GROWTH_PROVIDER_ID,
                Jade19EntityResponseCodec.STATUS_EFFECTS_PROVIDER_ID);
    }

    /** Block summary fragment for the enable log line. */
    protected String blockSummary() {
        return "object_name";
    }

    /**
     * Universal command-tree data for every handshake-era subclass: the per-version
     * label, live handshake count, wire-pinned provider ids, and the shared legacy
     * chest GUI. Compiled against each module's own bundle (C8 parity), so the
     * inventory surface links on every runtime this class executes on.
     */
    @Override
    public com.darkspirit69.jadebridge.universal.EraCommandBridge eraCommandBridge() {
        return new com.darkspirit69.jadebridge.universal.EraCommandBridge() {
            @Override
            public String eraLabel() {
                return adapterLabel();
            }

            @Override
            public int activeSessions() {
                return handshakes.activeCount();
            }

            @Override
            public List<String> blockProviderIds() {
                return Paper1216Adapter.this.blockProviderIds();
            }

            @Override
            public List<String> entityProviderIds() {
                return Paper1216Adapter.this.entityProviderIds();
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
                // Effective immediately (same cached config debugDrop and the
                // stage lines read) and persisted to config.yml so the flag
                // survives restarts — /jadebridge debug now works on every era.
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

    @Override
    public void enable(JavaPlugin plugin) {
        this.plugin = plugin;
        Messenger messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, SERVER_HANDSHAKE);
        messenger.registerOutgoingPluginChannel(plugin, RECEIVE_DATA);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_BLOCK, this);
        messenger.registerIncomingPluginChannel(plugin, REQUEST_ENTITY, this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, debugOn(),
                "enable listeners registered",
                "events=[" + getClass().getSimpleName() + "], channels out=["
                        + SERVER_HANDSHAKE + ", " + RECEIVE_DATA + "], channels in=["
                        + REQUEST_BLOCK + ", " + REQUEST_ENTITY + "]");
        for (Player player : Bukkit.getOnlinePlayers()) {
            sendServerHandshakeIfReady(player);
        }
        plugin.getLogger().info(adapterLabel() + " adapter registered; block " + blockSummary()
                + " and entity mob_growth/potion_effects enabled.");
    }

    /** Effective debug flag for this era's stage lines ({@code config.yml debug}). */
    protected boolean debugOn() {
        JavaPlugin active = plugin;
        return active != null && active.getConfig().getBoolean("debug", false);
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
        Player player = event.getPlayer();
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, debugOn(),
                "player JOIN received",
                "name=" + player.getName() + ", listening channels=" + player.getListeningPluginChannels());
        sendServerHandshakeIfReady(player);
    }

    @EventHandler
    public void onChannelRegistered(PlayerRegisterChannelEvent event) {
        Player player = event.getPlayer();
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, debugOn(),
                "player CHANNEL_REGISTER received",
                "channel=" + event.getChannel() + ", player=" + player.getName());
        if (plugin != null && handshakes.onChannelRegistered(player.getUniqueId(), event.getChannel())) {
            sendServerHandshake(player, true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        handshakes.onQuit(event.getPlayer().getUniqueId());
        requestPolicy.onQuit(event.getPlayer().getUniqueId());
    }

    private void sendServerHandshakeIfReady(Player player) {
        attemptServerHandshake(player, true);
    }

    private void attemptServerHandshake(Player player, boolean allowRetry) {
        if (plugin == null || !handshakes.onJoin(player.getUniqueId(),
                player.getListeningPluginChannels().contains(SERVER_HANDSHAKE))) {
            return;
        }
        sendServerHandshake(player, allowRetry);
    }

    /**
     * Sends the one-shot server handshake. A send that throws inside the event
     * handler releases the one-shot claim and schedules ONE delayed retry, so a
     * transient failure can never permanently strand the session — Jade never
     * retries its handshake (C10 Part 2, F3).
     */
    private void sendServerHandshake(Player player, boolean allowRetry) {
        JavaPlugin active = plugin;
        if (active == null) {
            return;
        }
        try {
            Jade19ServerHandshakeCodec.ServerHandshake ping = new Jade19ServerHandshakeCodec.ServerHandshake(
                    Map.of(), List.of(), blockProviderIds(), entityProviderIds());
            player.sendPluginMessage(active, SERVER_HANDSHAKE, Jade19ServerHandshakeCodec.encode(ping));
        } catch (RuntimeException | LinkageError e) {
            handshakes.unmarkHandshaken(player.getUniqueId());
            com.darkspirit69.jadebridge.universal.StageLog.failure(active, "player handshake FAILED",
                    "server_handshake send to " + player.getName() + " threw (" + e + ")"
                            + (allowRetry ? "; one retry scheduled" : "; no retry left"), e);
            if (allowRetry) {
                scheduleHandshakeRetry(player);
            }
            return;
        }
        com.darkspirit69.jadebridge.universal.StageLog.debug(active, debugOn(),
                "player handshake COMPLETED",
                "era=" + adapterLabel() + ", player=" + player.getName()
                        + ", channel=" + SERVER_HANDSHAKE);
        active.getLogger().info("Sent Jade " + jadeVersionLabel() + " server_handshake to " + player.getName());
    }

    /** One delayed, Folia-safe retry after a failed send; never loops. */
    private void scheduleHandshakeRetry(Player player) {
        JavaPlugin active = plugin;
        if (active == null) {
            return;
        }
        try {
            player.getScheduler().run(active, task -> {
                if (plugin != null && player.isOnline()) {
                    attemptServerHandshake(player, false);
                }
            }, null);
        } catch (RuntimeException | LinkageError e) {
            com.darkspirit69.jadebridge.universal.StageLog.failure(active, "player handshake FAILED",
                    "retry could not be scheduled for " + player.getName(), e);
        }
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] bytes) {
        JavaPlugin active = plugin;
        LegacyPluginMessageRouter.route(active, channel, REQUEST_BLOCK, REQUEST_ENTITY, bytes,
                regionSafeExecutor(active, player),
                (pluginInstance, payload) -> handleBlockRequest(player, payload),
                (pluginInstance, payload) -> handleEntityRequest(player, payload));
    }

    /**
     * Region-safe dispatch for incoming plugin messages: run inline when the current
     * thread owns the player's region (the Paper main thread always does), otherwise
     * schedule on the player's region scheduler. {@code Bukkit.getScheduler().runTask}
     * throws {@link UnsupportedOperationException} on Folia (CraftScheduler.handle is
     * region-disabled) and {@code Bukkit.isPrimaryThread()} does not identify the owning
     * region, so neither is used here.
     */
    protected static java.util.function.Consumer<Runnable> regionSafeExecutor(
            JavaPlugin active, Player player) {
        return work -> {
            if (Bukkit.isOwnedByCurrentRegion(player)) {
                work.run();
            } else {
                player.getScheduler().run(active, schedulerTask -> work.run(), null);
            }
        };
    }

    /** Era-neutral view of a decoded block request. */
    public record BlockRequestView(BlockHitResult hit, List<Integer> providerIndices) {
    }

    /** Era-neutral view of a decoded entity request (sync payloads are dropped). */
    public record EntityRequestView(int entityId, List<Integer> providerIndices) {
    }

    /** Decodes the era's block request payload into the neutral view. */
    protected BlockRequestView decodeBlockRequest(byte[] bytes, RegistryAccess registryAccess) {
        Jade19BlockRequestCodec.Request request = Jade19BlockRequestCodec.decode(bytes, registryAccess);
        return new BlockRequestView(request.hit(), request.providerIndices());
    }

    /** Encodes the era's block response payload. */
    protected byte[] encodeBlockResponse(RegistryAccess registryAccess, BlockPos pos, String blockId,
                                         byte[] objectName, Integer redstoneSignal) {
        return Jade19BlockResponseCodec.encode(registryAccess, pos, blockId, objectName);
    }

    /** Redstone signal for the redstone provider; null when the era has no such provider. */
    protected Integer blockRedstoneSignal(ServerPlayer player, BlockPos pos, BlockRequestView request,
                                          BlockEntity blockEntity) {
        return null;
    }

    /** Decodes the era's entity request payload into the neutral view. */
    protected EntityRequestView decodeEntityRequest(byte[] bytes, RegistryAccess registryAccess) {
        Jade19EntityRequestCodec.Request request = Jade19EntityRequestCodec.decode(bytes, registryAccess);
        return new EntityRequestView(request.entityId(), request.providerIndices());
    }

    protected void handleBlockRequest(Player player, byte[] bytes) {
        UUID playerId = player.getUniqueId();
        if (plugin == null || !requestPolicy.admit(playerId, bytes.length,
                isHandshaken(playerId),
                player.getListeningPluginChannels().contains(RECEIVE_DATA), System.currentTimeMillis())) {
            refuse(player, "block", "admission refused (handshaken=" + isHandshaken(playerId)
                    + ", receiveChannel=" + player.getListeningPluginChannels().contains(RECEIVE_DATA)
                    + ", bytes=" + bytes.length + ")");
            return;
        }
        try {
            ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
            BlockRequestView request = decodeBlockRequest(bytes, serverLevel(serverPlayer).registryAccess());
            respondWithBlockData(serverPlayer, request);
        } catch (Throwable e) {
            // Throwable: LinkageErrors (NoSuchMethodError etc.) are exactly the
            // kind of era-specific failure that otherwise vanishes as a timeout.
            logRejected("block", player, e);
        }
    }

    protected void respondWithBlockData(ServerPlayer player, BlockRequestView request) {
        BlockPos pos = request.hit().getBlockPos();
        // Cross-region hover reads are refused before any block state or block-entity
        // access (chest menu display names create menu state on the owning region).
        if (!Bukkit.isOwnedByCurrentRegion(serverLevel(player).getWorld(),
                pos.getX() >> 4, pos.getZ() >> 4, 1)) {
            refuse(player.getBukkitEntity(), "block",
                    "cross-region hover read refused for chunk " + (pos.getX() >> 4) + "," + (pos.getZ() >> 4));
            return;
        }
        boolean loaded = serverLevel(player).hasChunkAt(pos);
        if (!LegacyRequestPolicy.canReadBlock(pos.distToCenterSqr(player.position()),
                player.blockInteractionRange(), loaded)) {
            refuse(player.getBukkitEntity(), "block", "reach policy refused (dist2="
                    + pos.distToCenterSqr(player.position()) + ", range=" + player.blockInteractionRange()
                    + ", loaded=" + loaded + ")");
            return;
        }
        BlockState state = serverLevel(player).getBlockState(pos);
        if (state.isAir()) {
            refuse(player.getBukkitEntity(), "block",
                    "target block is air at " + pos.getX() + "," + pos.getY() + "," + pos.getZ());
            return;
        }

        byte[] encodedObjectName = null;
        BlockEntity blockEntity = serverLevel(player).getBlockEntity(pos);
        if (blockEntity instanceof Nameable nameable
                && request.providerIndices().contains(Jade19BlockRequestCodec.OBJECT_NAME_PROVIDER_INDEX)) {
            // Jade's server object-name provider streams the server-authoritative display component.
            net.minecraft.network.chat.Component component = null;
            if (nameable instanceof ChestBlockEntity && state.getBlock() instanceof ChestBlock) {
                MenuProvider menu = state.getMenuProvider(serverLevel(player), pos);
                if (menu != null) {
                    component = menu.getDisplayName();
                }
            }
            // Fallback when the menu provider is unavailable: a directly set
            // custom name must still surface (paper-1.21.7 intermittently
            // produced a name-less response while the name was stored).
            if (component == null && nameable.hasCustomName()) {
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

        // Version-stable block id: registry getKey and ResourceKey.location
        // both drift between the paperweight dev bundles and the runtime jar
        // on 1.21.11 (NoSuchMethodError DefaultedRegistry.getKey, missing
        // ResourceKey.location). descriptionId is the translation-key source
        // and reads "block.<registry id>" on every era.
        String descriptionId = state.getBlock().getDescriptionId();
        String blockId = descriptionId.startsWith("block.")
                ? descriptionId.substring("block.".length()) : descriptionId;
        byte[] response = encodeBlockResponse(serverLevel(player).registryAccess(), pos,
                blockId, encodedObjectName,
                blockRedstoneSignal(player, pos, request, blockEntity));
        player.getBukkitEntity().sendPluginMessage(plugin, RECEIVE_DATA, response);
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, debugOn(),
                "request served",
                "kind=block, player=" + player.getBukkitEntity().getName()
                        + ", pos=" + pos.toShortString()
                        + ", bytes=" + response.length);
    }

    protected void handleEntityRequest(Player player, byte[] bytes) {
        UUID playerId = player.getUniqueId();
        if (plugin == null || !requestPolicy.admitEntity(playerId, bytes.length,
                isHandshaken(playerId),
                player.getListeningPluginChannels().contains(RECEIVE_DATA), System.currentTimeMillis())) {
            refuse(player, "entity", "admission refused (handshaken=" + isHandshaken(playerId)
                    + ", receiveChannel=" + player.getListeningPluginChannels().contains(RECEIVE_DATA)
                    + ", bytes=" + bytes.length + ")");
            return;
        }
        try {
            ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
            EntityRequestView request = decodeEntityRequest(bytes, serverLevel(serverPlayer).registryAccess());
            Entity target = serverLevel(serverPlayer).getEntity(request.entityId());
            if (target == null) {
                refuse(player, "entity", "entity " + request.entityId() + " not found on the server");
                return;
            }
            // Cross-region entity reads are refused before any target field access.
            if (!Bukkit.isOwnedByCurrentRegion(target.getBukkitEntity())) {
                refuse(player, "entity", "entity " + request.entityId() + " owned by another region");
                return;
            }
            boolean targetable = target != serverPlayer && canBeTarget(target, serverPlayer);
            boolean loaded = serverLevel(serverPlayer).hasChunkAt(target.blockPosition());
            if (!LegacyRequestPolicy.canReadEntity(serverPlayer.distanceToSqr(target),
                    serverPlayer.entityInteractionRange(), loaded, target.isRemoved(), targetable)) {
                refuse(player, "entity", "entity " + request.entityId() + " refused by reach policy (dist2="
                        + serverPlayer.distanceToSqr(target) + ", range=" + serverPlayer.entityInteractionRange()
                        + ", loaded=" + loaded + ", removed=" + target.isRemoved()
                        + ", targetable=" + targetable + ")");
                return;
            }
            respondWithEntityData(serverPlayer, target, request);
        } catch (Throwable e) {
            logRejected("entity", player, e);
        }
    }

    /** Builds and sends the entity data response for an accepted target. */
    protected void respondWithEntityData(ServerPlayer player, Entity target, EntityRequestView request) {
        Integer growthTicks = null;
        List<MobEffectInstance> visibleEffects = List.of();
        if (request.providerIndices().contains(Jade19EntityRequestCodec.MOB_GROWTH_PROVIDER_INDEX)) {
            if (target instanceof AgeableMob ageable) {
                growthTicks = LegacyEntityProviderPolicy.mobGrowthTicksFromAge(ageable.getAge());
            } else if (target instanceof Tadpole tadpole) {
                growthTicks = LegacyEntityProviderPolicy.mobGrowthTicksFromTadpole(
                        LegacyEntityProviderPolicy.tadpoleTicksLeft(tadpole));
            }
        }
        if (request.providerIndices().contains(Jade19EntityRequestCodec.STATUS_EFFECTS_PROVIDER_INDEX)
                && target instanceof LivingEntity living) {
            visibleEffects = living.getActiveEffects().stream().filter(MobEffectInstance::isVisible).toList();
        }
        RegistryAccess registryAccess = serverLevel(player).registryAccess();
        byte[] response = Jade19EntityResponseCodec.encode(registryAccess, target.getId(), growthTicks, visibleEffects);
        player.getBukkitEntity().sendPluginMessage(plugin, RECEIVE_DATA, response);
        com.darkspirit69.jadebridge.universal.StageLog.debug(plugin, debugOn(),
                "request served",
                "kind=entity, player=" + player.getBukkitEntity().getName()
                        + ", entityId=" + target.getId()
                        + ", bytes=" + response.length);
    }

    /** Whether the client completed the announcement-channel handshake for this player. */
    protected boolean isHandshaken(UUID playerId) {
        return handshakes.isHandshaken(playerId);
    }

    /**
     * Debug-gated drop trace: silent early returns in the request handlers are
     * invisible in CI otherwise (the wire bot only ever sees a missing reply).
     * Only logged when the era config has {@code debug: true}.
     */
    private void debugDrop(String reason) {
        JavaPlugin active = plugin;
        if (active != null && active.getConfig().getBoolean("debug", false)) {
            active.getLogger().info("Dropped Jade " + jadeVersionLabel() + " request: " + reason);
        }
    }

    /**
     * Refuses a request at a policy gate and names the cause twice: the
     * debug-gated server log, and a {@code jade:wire_error} answer so the CI
     * annotation shows which gate fired (job logs are not retrievable).
     * Jade 17-21 negative tests are era-skipped and never wait on silence;
     * the 26.x handlers are a separate stack and unaffected.
     */
    private void refuse(Player player, String kind, String reason) {
        // Always-on (not debug-gated): a rejected request names itself in the
        // console with the full context — the live-vs-CI gap must never hide
        // behind the debug flag (C10 Part 1).
        com.darkspirit69.jadebridge.universal.StageLog.failure(plugin, "request REJECTED",
                "kind=" + kind + ", player=" + player.getName() + ", reason=" + reason, null);
        debugDrop(kind + " " + reason);
        sendWireError(kind, player, reason);
    }

    private void logRejected(String kind, Player player, Throwable e) {
        JavaPlugin active = plugin;
        if (active != null) {
            // WARNING (not FINE): a rejected request means the wire contract
            // broke somewhere, and CI job logs are unreachable — the server
            // console is the only place the cause can surface. The full
            // throwable is logged, never only its message (C10 Part 1).
            com.darkspirit69.jadebridge.universal.StageLog.failure(active, "request REJECTED",
                    "kind=" + kind + ", player=" + player.getName() + ", malformed request", e);
            active.getLogger().log(Level.WARNING,
                    "Rejected malformed Jade " + jadeVersionLabel() + " " + kind + " request from " + player.getName(), e);
        }
        sendWireError(kind, player, String.valueOf(e));
    }

    /**
     * Diagnostic answer for an exception-rejected request: CI job logs are not
     * always retrievable, so the cause is also surfaced to the wire client as a
     * {@code jade:wire_error} compound (the wire bot fails with the message in
     * its annotation). Policy refusals keep their documented silence — only
     * exception paths answer, and only so the failure names itself.
     */
    private void sendWireError(String kind, Player player, String detail) {
        JavaPlugin active = plugin;
        if (active == null) {
            return;
        }
        com.darkspirit69.jadebridge.universal.StageLog.debug(active, debugOn(),
                "request wire_error",
                "kind=" + kind + ", player=" + player.getName() + ", payload=" + kind + ": " + detail);
        try {
            CompoundTag error = new CompoundTag();
            error.putString("jade:wire_error", kind + ": " + detail);
            RegistryFriendlyByteBuf output = new RegistryFriendlyByteBuf(
                    Unpooled.buffer(), serverLevel(((CraftPlayer) player).getHandle()).registryAccess());
            try {
                ByteBufCodecs.COMPOUND_TAG.encode(output, error);
                byte[] bytes = new byte[output.readableBytes()];
                output.readBytes(bytes);
                player.sendPluginMessage(active, RECEIVE_DATA, bytes);
            } finally {
                output.release();
            }
        } catch (Exception sendFailure) {
            active.getLogger().log(Level.FINE, "wire error diagnostic could not be sent to "
                    + player.getName(), sendFailure);
        }
    }

    /**
     * The server level of a server player. Resolves through {@code Entity#level()}, the
     * declaring type present on every supported runtime: a receiver typed {@code ServerPlayer}
     * emits {@code ServerPlayer.level():ServerLevel} — a covariant override that exists only
     * on newer bundles (compiled against 1.21.6) and is absent on Paper 1.21.1, where the
     * constant-pool descriptor itself threw {@code NoSuchMethodError} on every entity request.
     */
    protected static ServerLevel serverLevel(ServerPlayer player) {
        return (ServerLevel) ((Entity) player).level();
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
