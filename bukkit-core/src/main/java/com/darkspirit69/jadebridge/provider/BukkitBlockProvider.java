package com.darkspirit69.jadebridge.provider;

import java.util.Objects;
import java.util.Optional;

/** Pure Bukkit block gameplay gate and provider-specific JDK stream value. */
public interface BukkitBlockProvider extends BukkitProvider {
    boolean shouldRequestData(BlockTarget target);

    /** Empty means that upstream omits this UID for the current target state. */
    Optional<byte[]> streamData(BlockTarget target);

    default Optional<byte[]> evaluate(BlockTarget target) {
        Objects.requireNonNull(target, "target");
        return shouldRequestData(target) ? streamData(target) : Optional.empty();
    }
}
