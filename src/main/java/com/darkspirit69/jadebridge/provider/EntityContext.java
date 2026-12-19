package com.darkspirit69.jadebridge.provider;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Everything an entity provider may look at while answering one request. */
public final class EntityContext extends ProviderContext {

    private final Entity entity;
    private final Vec3 hitVec;

    public EntityContext(
            ServerPlayer player,
            Entity entity,
            Vec3 hitVec,
            boolean showDetails,
            CompoundTag data,
            RegistryFriendlyByteBuf buffer,
            ProviderRuntime runtime) {
        super(player, showDetails, data, buffer, runtime);
        this.entity = entity;
        this.hitVec = hitVec;
    }

    public Entity entity() {
        return entity;
    }

    public <T extends Entity> T entity(Class<T> type) {
        if (!type.isInstance(entity)) {
            throw new IllegalStateException("Expected entity " + type.getSimpleName());
        }
        return type.cast(entity);
    }

    public Vec3 hitVec() {
        return hitVec;
    }

    @Nullable
    public Object target() {
        return entity;
    }
}
