package com.darkspirit69.jadebridge.adapter.mc1_21_11.protocol;

import com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol.BlockRequestWire;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Decoder for Jade 21.1.6 BlockAccessorImpl.SyncData and RequestBlockPacket.CODEC.
 * Verified at fabric-21.1.6 (b068e32393fd8239cc0cbb28def5454033dc7360):
 * BlockAccessorImpl.java:255-274 and RequestBlockPacket.java:17-29.
 */
public final class Jade21BlockRequestCodec {
    public static final int OBJECT_NAME_PROVIDER_INDEX = 0;
    public static final int REDSTONE_PROVIDER_INDEX = 1;
    public static final int MAX_PROVIDERS = 256;
    public static final int MAX_PACKET_BYTES = 32 * 1024;

    private Jade21BlockRequestCodec() {
    }

    public static Request decode(byte[] bytes, RegistryAccess registryAccess) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_PACKET_BYTES) {
            throw new IllegalArgumentException("Invalid Jade request_block payload length");
        }
        RegistryFriendlyByteBuf input = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), registryAccess);
        try {
            // fabric-21.1.6 SyncData order: BOOL, BlockHitResult, optional ItemStack, CompoundTag.
            boolean showDetails = ByteBufCodecs.BOOL.decode(input);
            BlockHitResult hit = input.readBlockHitResult();
            ItemStack fakeBlock = ItemStack.OPTIONAL_STREAM_CODEC.decode(input);
            CompoundTag syncData = ByteBufCodecs.COMPOUND_TAG.decode(input);
            return new Request(showDetails, hit, fakeBlock, syncData,
                    BlockRequestWire.readProviders(input, OBJECT_NAME_PROVIDER_INDEX, REDSTONE_PROVIDER_INDEX));
        } catch (IndexOutOfBoundsException e) {
            throw new IllegalArgumentException("Truncated Jade request_block payload", e);
        } catch (RuntimeException e) {
            if (e instanceof IllegalArgumentException illegal) {
                throw illegal;
            }
            throw new IllegalArgumentException("Malformed Jade request_block payload", e);
        } finally {
            input.release();
        }
    }

    public record Request(boolean showDetails, BlockHitResult hit, ItemStack fakeBlock,
                          CompoundTag syncData, List<Integer> providerIndices) {
    }
}
