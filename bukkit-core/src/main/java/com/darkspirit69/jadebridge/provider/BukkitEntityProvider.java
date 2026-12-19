package com.darkspirit69.jadebridge.provider;

import java.util.Optional;
import org.bukkit.entity.Entity;

/** Pure Bukkit entity gameplay gate and provider-specific JDK stream value. */
public interface BukkitEntityProvider extends BukkitProvider {
    boolean shouldRequestData(Entity entity);

    /** Empty means that upstream omits this UID for the current entity state. */
    Optional<byte[]> streamData(Entity entity);

    default Optional<byte[]> evaluate(Entity entity) {
        return shouldRequestData(entity) ? streamData(entity) : Optional.empty();
    }
}
