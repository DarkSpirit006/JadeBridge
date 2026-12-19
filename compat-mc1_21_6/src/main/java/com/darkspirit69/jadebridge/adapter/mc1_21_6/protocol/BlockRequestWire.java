package com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * Shared provider-index list reader for the Jade {@code request_block} payload,
 * compiled into every 1.21 module from this tree. The caller passes the wire indices
 * this era advertises; the payload must end exactly after the list.
 */
public final class BlockRequestWire {
    private static final int MAX_PROVIDERS = 256;

    private BlockRequestWire() {
    }

    public static List<Integer> readProviders(RegistryFriendlyByteBuf input, int... allowedIndices) {
        int count = input.readVarInt();
        if (count < 0 || count > MAX_PROVIDERS) {
            throw new IllegalArgumentException("Invalid Jade block provider count: " + count);
        }
        List<Integer> providerIndices = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            int providerIndex = input.readVarInt();
            boolean allowed = false;
            for (int allowedIndex : allowedIndices) {
                if (providerIndex == allowedIndex) {
                    allowed = true;
                    break;
                }
            }
            if (!allowed) {
                throw new IllegalArgumentException("Unknown Jade block provider index: " + providerIndex);
            }
            if (providerIndices.contains(providerIndex)) {
                throw new IllegalArgumentException("Duplicate Jade block provider index: " + providerIndex);
            }
            providerIndices.add(providerIndex);
        }
        if (input.isReadable()) {
            throw new IllegalArgumentException("Trailing bytes in Jade request_block payload");
        }
        return List.copyOf(providerIndices);
    }
}
