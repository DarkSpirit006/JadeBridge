package com.darkspirit69.jadebridge.universal;

/** A concrete adapter choice; no implementation class is referenced directly by the bootstrap. */
public record AdapterSelection(
        String minecraftVersion,
        ServerPlatform platform,
        int minimumJava,
        String implementationClass) {
}
