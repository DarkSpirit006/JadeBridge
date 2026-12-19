package com.darkspirit69.jadebridge.adapter.mc1_21_11;

import com.darkspirit69.jadebridge.adapter.mc1_21_6.Paper1216Adapter;
import com.darkspirit69.jadebridge.adapter.mc1_21_11.protocol.Jade21BlockRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_11.protocol.Jade21BlockResponseCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_11.protocol.Jade21EntityRequestCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CalibratedSculkSensorBlockEntity;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.CalibratedSculkSensorBlock;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;

/**
 * Paper 1.21.11 adapter for Jade 21.1.6 legacy server_handshake and request channels.
 * Shares the 1.21.6 adapter body; keeps the 1.21.11 identity, the redstone block
 * provider (comparator output and calibrated sculk sensor signal), and the event
 * entry points.
 */
public class Paper12111Adapter extends Paper1216Adapter {

    private static final String ADAPTER_LABEL = "Paper 1.21.11 Jade 21.1.6";
    private static final String JADE_VERSION = "21.1.6";

    @Override
    protected String adapterLabel() {
        return ADAPTER_LABEL;
    }

    @Override
    protected String jadeVersionLabel() {
        return JADE_VERSION;
    }

    @Override
    protected List<String> blockProviderIds() {
        return List.of(
                Jade21BlockResponseCodec.OBJECT_NAME_PROVIDER_ID,
                Jade21BlockResponseCodec.REDSTONE_PROVIDER_ID);
    }

    @Override
    protected String blockSummary() {
        return "object_name/redstone";
    }

    @Override
    protected Integer blockRedstoneSignal(ServerPlayer player, BlockPos pos, BlockRequestView request,
                                          BlockEntity blockEntity) {
        Integer redstoneSignal = null;
        if (request.providerIndices().contains(Jade21BlockRequestCodec.REDSTONE_PROVIDER_INDEX)) {
            if (blockEntity instanceof ComparatorBlockEntity comparator) {
                redstoneSignal = comparator.getOutputSignal();
            } else if (blockEntity instanceof CalibratedSculkSensorBlockEntity) {
                Direction direction = state(player, pos).getValue(CalibratedSculkSensorBlock.FACING).getOpposite();
                BlockPos signalPos = pos.relative(direction);
                if (serverLevel(player).hasChunkAt(signalPos)) {
                    redstoneSignal = serverLevel(player).getSignal(signalPos, direction);
                }
            }
        }
        return redstoneSignal;
    }

    private static BlockState state(ServerPlayer player, BlockPos pos) {
        return serverLevel(player).getBlockState(pos);
    }

    @Override
    protected byte[] encodeBlockResponse(RegistryAccess registryAccess, BlockPos pos, String blockId,
                                         String objectName, Integer redstoneSignal) {
        return Jade21BlockResponseCodec.encode(registryAccess, pos, blockId, objectName, redstoneSignal);
    }

    @Override
    protected BlockRequestView decodeBlockRequest(byte[] bytes, RegistryAccess registryAccess) {
        Jade21BlockRequestCodec.Request request = Jade21BlockRequestCodec.decode(bytes, registryAccess);
        return new BlockRequestView(request.hit(), request.providerIndices());
    }

    @Override
    protected EntityRequestView decodeEntityRequest(byte[] bytes, RegistryAccess registryAccess) {
        Jade21EntityRequestCodec.Request request = Jade21EntityRequestCodec.decode(bytes, registryAccess);
        return new EntityRequestView(request.entityId(), request.providerIndices());
    }
    @EventHandler
    @Override
    public void onJoin(PlayerJoinEvent event) {
        super.onJoin(event);
    }
    @EventHandler
    @Override
    public void onChannelRegistered(PlayerRegisterChannelEvent event) {
        super.onChannelRegistered(event);
    }
    @EventHandler
    @Override
    public void onQuit(PlayerQuitEvent event) {
        super.onQuit(event);
    }
}
