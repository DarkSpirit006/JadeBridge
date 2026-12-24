package com.darkspirit69.jadebridge.provider;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * Everything a block provider may look at while answering one request, plus the
 * response tag and the buffer used to stream-codec values into NBT.
 */
public final class BlockContext extends ProviderContext {

    private final BlockHitResult hit;
    private final BlockState state;
    @Nullable
    private final BlockEntity blockEntity;

    public BlockContext(
            ServerPlayer player,
            BlockHitResult hit,
            BlockState state,
            @Nullable BlockEntity blockEntity,
            boolean showDetails,
            CompoundTag data,
            RegistryFriendlyByteBuf buffer,
            ProviderRuntime runtime) {
        super(player, showDetails, data, buffer, runtime);
        this.hit = hit;
        this.state = state;
        this.blockEntity = blockEntity;
    }

    public BlockHitResult hit() {
        return hit;
    }

    public BlockPos pos() {
        return hit.getBlockPos();
    }

    public BlockState state() {
        return state;
    }

    @Nullable
    public BlockEntity blockEntity() {
        return blockEntity;
    }

    public <T extends BlockEntity> T blockEntity(Class<T> type) {
        if (!type.isInstance(blockEntity)) {
            throw new IllegalStateException("Expected block entity " + type.getSimpleName());
        }
        return type.cast(blockEntity);
    }
}
