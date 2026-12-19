package com.darkspirit69.jadebridge.adapter.mc1_21_11.protocol;

import com.darkspirit69.jadebridge.legacy.LegacyRequestPolicyCore;
import java.util.UUID;

/** Version-package facade over the common, protocol-independent legacy request policy. */
public final class LegacyRequestPolicy extends LegacyRequestPolicyCore {
    public static final int MAX_PACKET_BYTES = LegacyRequestPolicyCore.MAX_PACKET_BYTES;
    public static final int REQUESTS_PER_SECOND = LegacyRequestPolicyCore.REQUESTS_PER_SECOND;

    public boolean admit(UUID playerId, int payloadBytes, boolean handshaken,
                         boolean receiveChannelRegistered, long nowMillis) {
        return admitBlock(playerId, payloadBytes, handshaken, receiveChannelRegistered, nowMillis);
    }
}
