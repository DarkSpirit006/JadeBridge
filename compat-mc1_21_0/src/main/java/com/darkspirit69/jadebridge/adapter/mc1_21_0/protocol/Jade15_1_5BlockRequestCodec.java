package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Jade 15.1.5 BlockAccessorImpl.SyncData plus RequestBlockPacket (no provider-index suffix). */
public final class Jade15_1_5BlockRequestCodec {
    private Jade15_1_5BlockRequestCodec() { }

    public static Request decode(byte[] bytes, RegistryAccess registries) {
        if (bytes == null || bytes.length == 0 || bytes.length > 32 * 1024) {
            throw new IllegalArgumentException("Invalid Jade request_block length");
        }
        RegistryFriendlyByteBuf in = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), registries);
        try {
            boolean details = ByteBufCodecs.BOOL.decode(in);
            BlockHitResult hit = in.readBlockHitResult();
            BlockState clientState = ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY).decode(in);
            if (clientState == null) throw new IllegalArgumentException("Unknown block-state id");
            ItemStack fakeBlock = ItemStack.OPTIONAL_STREAM_CODEC.decode(in);
            if (in.isReadable()) throw new IllegalArgumentException("Trailing request_block bytes");
            return new Request(details, hit, clientState, fakeBlock);
        } catch (RuntimeException e) {
            if (e instanceof IllegalArgumentException illegal) throw illegal;
            throw new IllegalArgumentException("Truncated or malformed Jade request_block", e);
        } finally {
            in.release();
        }
    }

    public record Request(boolean showDetails, BlockHitResult hit, BlockState clientState, ItemStack fakeBlock) { }
}
