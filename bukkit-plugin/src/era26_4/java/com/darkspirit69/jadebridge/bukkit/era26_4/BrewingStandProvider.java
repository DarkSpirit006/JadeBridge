package com.darkspirit69.jadebridge.bukkit.era26_4;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.protocol.ProviderValueCodecs;
import com.darkspirit69.jadebridge.provider.BlockTarget;
import com.darkspirit69.jadebridge.provider.BukkitBlockProvider;
import java.util.Optional;
import org.bukkit.block.BrewingStand;

/** Jade 26.4 {@code minecraft:brewing_stand}: fuel and brew time as consecutive VarInts. */
public final class BrewingStandProvider implements BukkitBlockProvider {
    public static final ResourceId UID = ResourceId.parse("minecraft:brewing_stand");
    public static final BrewingStandProvider INSTANCE = new BrewingStandProvider();

    private BrewingStandProvider() {
    }

    @Override
    public ResourceId uid() {
        return UID;
    }

    @Override
    public boolean shouldRequestData(BlockTarget target) {
        return target.state(BrewingStand.class).isPresent();
    }

    @Override
    public Optional<byte[]> streamData(BlockTarget target) {
        return target.state(BrewingStand.class).map(stand -> ProviderValueCodecs.varIntPair(
                stand.getFuelLevel(), stand.getBrewingTime()));
    }
}
