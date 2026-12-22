package com.darkspirit69.jadebridge.universal;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Bootstrap-facing seam over the existing update system
 * (UpdateLifecycle/UpdateService/ModrinthReleaseClient/VersionComparator).
 *
 * <p>The implementation lives with those classes in the universal artifact and
 * is discovered through {@code META-INF/services} so the bootstrap compiles
 * against this interface only. Discovery fails soft: when no implementation is
 * present the command tree reports {@code update check: unavailable (...)}
 * instead of throwing at the sender.
 */
public interface UpdateGate {

    /** Binds the running plugin instance; called once during enable. */
    void bind(JavaPlugin plugin);

    /**
     * Starts an asynchronous, cached, coalesced update check and reports the
     * result to the sender (players receive the clickable Modrinth version-page
     * link; console prints the bare URL). Never throws to the sender.
     */
    void checkNow(CommandSender sender);

    /**
     * One-line state for the status view, e.g. {@code "not checked yet"},
     * {@code "latest known release: v2.0.0"}, or
     * {@code "unavailable (could not reach Modrinth)"}.
     */
    String stateLine();

    /** Releases scheduler/executor resources; default no-op for simple gates. */
    default void close() {
        // no resources to release
    }
}
