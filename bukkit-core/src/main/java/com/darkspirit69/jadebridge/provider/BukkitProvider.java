package com.darkspirit69.jadebridge.provider;

import com.darkspirit69.jadebridge.ResourceId;

/** Common identity and tooltip priority for a pure Bukkit server-data provider. */
public interface BukkitProvider {
    ResourceId uid();

    /** Lower values run first, matching Jade's tooltip priority ordering. */
    default int priority() {
        return 0;
    }
}
