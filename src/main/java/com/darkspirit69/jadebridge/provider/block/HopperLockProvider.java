package com.darkspirit69.jadebridge.provider.block;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.provider.BlockContext;
import com.darkspirit69.jadebridge.provider.BlockDataProvider;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** {@code minecraft:hopper_lock} — whether the hopper is disabled by redstone. */
public final class HopperLockProvider implements BlockDataProvider {

    public static final HopperLockProvider INSTANCE = new HopperLockProvider();
    public static final ResourceId ID = ResourceId.withDefaultNamespace("hopper_lock");

    private HopperLockProvider() {
    }

    @Override
    public ResourceId id() {
        return ID;
    }

    @Override
    public void appendServerData(BlockContext context) {
        boolean locked = !context.state().getValue(BlockStateProperties.ENABLED);
        context.put(ID, ByteBufCodecs.BOOL, locked);
    }
}
