package com.darkspirit69.jadebridge.provider;

import com.darkspirit69.jadebridge.ResourceId;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamEncoder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Shared request-scoped state for the block and entity provider contexts: the
 * requesting player, the response tag and stream buffer, and the streamed-value
 * encode helper. Era/provider-specific views stay on the concrete contexts.
 */
public abstract class ProviderContext {

    private final ServerPlayer player;
    private final ServerLevel level;
    private final boolean showDetails;
    private final CompoundTag data;
    private final RegistryFriendlyByteBuf buffer;
    private final ProviderRuntime runtime;

    protected ProviderContext(ServerPlayer player, boolean showDetails, CompoundTag data,
            RegistryFriendlyByteBuf buffer, ProviderRuntime runtime) {
        this.player = player;
        this.level = player.level();
        this.showDetails = showDetails;
        this.data = data;
        this.buffer = buffer;
        this.runtime = java.util.Objects.requireNonNull(runtime, "runtime");
    }

    public ServerPlayer player() {
        return player;
    }

    public ServerLevel level() {
        return level;
    }

    public boolean showDetails() {
        return showDetails;
    }

    public CompoundTag data() {
        return data;
    }

    public ProviderRuntime runtime() {
        return runtime;
    }

    public RegistryFriendlyByteBuf buffer() {
        return buffer;
    }

    /**
     * Encodes a streamed value the same way Jade's {@code AccessorImpl.encodeAsNbt} does:
     * raw codec bytes stored as a byte array tag under the provider id.
     */
    public <V> void put(ResourceId id, StreamEncoder<? super RegistryFriendlyByteBuf, V> codec, V value) {
        buffer.clear();
        codec.encode(buffer, value);
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.readBytes(bytes);
        buffer.clear();
        data.put(id.toString(), new ByteArrayTag(bytes));
    }
}
