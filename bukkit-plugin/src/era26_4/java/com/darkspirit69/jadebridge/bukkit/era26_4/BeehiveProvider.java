package com.darkspirit69.jadebridge.bukkit.era26_4;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.protocol.ProviderValueCodecs;
import com.darkspirit69.jadebridge.provider.BlockTarget;
import com.darkspirit69.jadebridge.provider.BukkitBlockProvider;
import java.util.Optional;
import org.bukkit.block.Beehive;
import org.bukkit.block.EntityBlockStorage;

/** Jade 26.4 {@code minecraft:beehive}: signed occupant count; positive denotes a full hive. */
public final class BeehiveProvider implements BukkitBlockProvider {
    public static final ResourceId UID = ResourceId.parse("minecraft:beehive");
    public static final BeehiveProvider INSTANCE = new BeehiveProvider();

    private BeehiveProvider() {
    }

    @Override
    public ResourceId uid() {
        return UID;
    }

    @Override
    public boolean shouldRequestData(BlockTarget target) {
        return target.state(Beehive.class).isPresent();
    }

    @Override
    public Optional<byte[]> streamData(BlockTarget target) {
        return target.state(Beehive.class).map(BeehiveProvider::encodeOccupants);
    }

    private static byte[] encodeOccupants(Beehive beehive) {
        EntityBlockStorage<?> storage = beehive;
        int occupants = storage.getEntityCount();
        int maximum = storage.getMaxEntities();
        boolean full = storage.isFull();
        boolean expectedFull = maximum > 0 && occupants >= maximum;
        if (occupants < 0 || maximum < 0 || occupants > maximum || occupants > Byte.MAX_VALUE
                || full != expectedFull) {
            throw new IllegalStateException("Invalid Bukkit beehive storage state: occupants=" + occupants
                    + ", maximum=" + maximum + ", full=" + full);
        }
        return ProviderValueCodecs.signedByte((byte) (full ? occupants : -occupants));
    }
}
