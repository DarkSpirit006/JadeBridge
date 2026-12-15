package com.darkspirit69.jadebridge.bukkit.era26_4;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.protocol.ProviderValueCodecs;
import com.darkspirit69.jadebridge.provider.BlockTarget;
import com.darkspirit69.jadebridge.provider.BukkitBlockProvider;
import java.util.Optional;
import org.bukkit.block.data.type.Hopper;

/** Jade 26.4 {@code minecraft:hopper_lock}; uses BlockData without a BlockState snapshot. */
public final class HopperLockProvider implements BukkitBlockProvider {
    public static final ResourceId UID = ResourceId.parse("minecraft:hopper_lock");
    public static final HopperLockProvider INSTANCE = new HopperLockProvider();
    public static final int TOOLTIP_PRIORITY = -10090;

    private HopperLockProvider() {
    }

    @Override
    public ResourceId uid() {
        return UID;
    }

    @Override
    public int priority() {
        return TOOLTIP_PRIORITY;
    }

    @Override
    public boolean shouldRequestData(BlockTarget target) {
        return target.blockData(Hopper.class).isPresent();
    }

    @Override
    public Optional<byte[]> streamData(BlockTarget target) {
        return target.blockData(Hopper.class)
                .map(hopper -> ProviderValueCodecs.bool(!hopper.isEnabled()));
    }
}
