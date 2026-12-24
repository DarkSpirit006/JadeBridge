package com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * Shared provider-index list reader for the Jade {@code request_entity} payload,
 * compiled into every 1.21 module from this tree. The two advertised indices are
 * wire-pinned (0 = mob_growth, 1 = potion_effects) and the payload must end exactly
 * after the list.
 */
public final class EntityRequestWire {
    private static final int MOB_GROWTH_PROVIDER_INDEX = 0;
    private static final int STATUS_EFFECTS_PROVIDER_INDEX = 1;
    private static final int MAX_PROVIDERS = 256;

    private EntityRequestWire() {
    }

    public static List<Integer> readProviders(RegistryFriendlyByteBuf input) {
        int count = input.readVarInt();
        if (count < 0 || count > MAX_PROVIDERS) {
            throw new IllegalArgumentException("Invalid Jade entity provider count: " + count);
        }
        List<Integer> providerIndices = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            int providerIndex = input.readVarInt();
            if (providerIndex != MOB_GROWTH_PROVIDER_INDEX
                    && providerIndex != STATUS_EFFECTS_PROVIDER_INDEX) {
                throw new IllegalArgumentException("Unknown Jade entity provider index: " + providerIndex);
            }
            if (providerIndices.contains(providerIndex)) {
                throw new IllegalArgumentException("Duplicate Jade entity provider index: " + providerIndex);
            }
            providerIndices.add(providerIndex);
        }
        if (input.isReadable()) {
            throw new IllegalArgumentException("Trailing bytes in Jade request_entity payload");
        }
        return List.copyOf(providerIndices);
    }
}
