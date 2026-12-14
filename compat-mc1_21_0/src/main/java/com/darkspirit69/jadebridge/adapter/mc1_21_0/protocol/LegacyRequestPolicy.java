package com.darkspirit69.jadebridge.adapter.mc1_21_0.protocol;

import com.darkspirit69.jadebridge.legacy.LegacyRequestPolicyCore;
import java.util.UUID;

/** Version-package facade over the common, protocol-independent legacy request policy. */
public final class LegacyRequestPolicy {
    public static final int MAX_PACKET_BYTES = LegacyRequestPolicyCore.MAX_PACKET_BYTES;
    public static final int REQUESTS_PER_SECOND = LegacyRequestPolicyCore.REQUESTS_PER_SECOND;
    private final LegacyRequestPolicyCore core = new LegacyRequestPolicyCore();

    public boolean admit(UUID playerId, int payloadBytes, boolean handshaken,
                         boolean receiveChannelRegistered, long nowMillis) {
        return core.admitBlock(playerId, payloadBytes, handshaken, receiveChannelRegistered, nowMillis);
    }

    public boolean admitEntity(UUID playerId, int payloadBytes, boolean handshaken,
                               boolean receiveChannelRegistered, long nowMillis) {
        return core.admitEntity(playerId, payloadBytes, handshaken, receiveChannelRegistered, nowMillis);
    }

    public static boolean canReadBlock(double distanceSquared, double interactionRange, boolean chunkLoaded) {
        return LegacyRequestPolicyCore.canReadBlock(distanceSquared, interactionRange, chunkLoaded);
    }

    public static boolean canReadEntity(double distanceSquared, double interactionRange,
                                        boolean entityLoaded, boolean entityRemoved, boolean targetable) {
        return LegacyRequestPolicyCore.canReadEntity(
                distanceSquared, interactionRange, entityLoaded, entityRemoved, targetable);
    }

    /** Mirrors Jade's server-side entity visibility gate. */
    public static boolean isTargetVisible(boolean removed, boolean spectator, boolean ridingPlayer,
                                         boolean unpickableDragon, boolean invisible,
                                         boolean living, boolean hasArmor) {
        return LegacyRequestPolicyCore.isTargetVisible(
                removed, spectator, ridingPlayer, unpickableDragon, invisible, living, hasArmor);
    }

    public void onQuit(UUID playerId) {
        core.onQuit(playerId);
    }

    public void clear() {
        core.clear();
    }
}
