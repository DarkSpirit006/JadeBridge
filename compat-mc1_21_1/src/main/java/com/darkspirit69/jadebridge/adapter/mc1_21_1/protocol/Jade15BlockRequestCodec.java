package com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Decoder matching Jade 15.11.1 BlockAccessorImpl.SyncData and RequestBlockPacket.CODEC. */
public final class Jade15BlockRequestCodec {
    public static final int OBJECT_NAME_PROVIDER_INDEX = 0;
    public static final int MAX_PROVIDERS = 256;

    private Jade15BlockRequestCodec() {
    }

    public static Request decode(byte[] bytes, RegistryAccess registryAccess) {
        if (bytes == null || bytes.length == 0 || bytes.length > 32 * 1024) {
            throw new IllegalArgumentException("Invalid Jade request_block payload length");
        }
        RegistryFriendlyByteBuf input = new RegistryFriendlyByteBuf(
                Unpooled.wrappedBuffer(bytes), registryAccess);
        try {
            // Field order copied from upstream SyncData.STREAM_CODEC:
            // BOOL, BlockHitResult, BLOCK_STATE_REGISTRY id, OPTIONAL_STREAM_CODEC ItemStack.
            boolean showDetails = ByteBufCodecs.BOOL.decode(input);
            BlockHitResult hit = input.readBlockHitResult();
            BlockState clientState = ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY).decode(input);
            if (clientState == null) {
                throw new IllegalArgumentException("Unknown client block-state registry id");
            }
            ItemStack fakeBlock = ItemStack.OPTIONAL_STREAM_CODEC.decode(input);
            int count = input.readVarInt();
            if (count < 0 || count > MAX_PROVIDERS) {
                throw new IllegalArgumentException("Invalid Jade provider count: " + count);
            }
            List<Integer> providerIndices = new ArrayList<>(count);
            for (int index = 0; index < count; index++) {
                int providerIndex = input.readVarInt();
                if (providerIndex != OBJECT_NAME_PROVIDER_INDEX) {
                    throw new IllegalArgumentException("Unknown block provider index: " + providerIndex);
                }
                providerIndices.add(providerIndex);
            }
            if (input.isReadable()) {
                throw new IllegalArgumentException("Trailing bytes in Jade request_block payload");
            }
            return new Request(showDetails, hit, clientState, fakeBlock, List.copyOf(providerIndices));
        } catch (IndexOutOfBoundsException e) {
            throw new IllegalArgumentException("Truncated Jade request_block payload", e);
        } finally {
            input.release();
        }
    }

    public record Request(
            boolean showDetails,
            BlockHitResult hit,
            BlockState clientState,
            ItemStack fakeBlock,
            List<Integer> providerIndices) {
    }
}
