package com.darkspirit69.jadebridge.update;

import com.darkspirit69.jadebridge.universal.UpdateGate;
import java.util.Objects;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Bootstrap-visible implementation of {@link UpdateGate}, backed by the
 * existing neutral update lifecycle (6-hour cache, in-flight coalescing,
 * fail-soft results). Discovered from the universal artifact through
 * {@code META-INF/services} so the bootstrap never compiles against these
 * classes directly.
 */
public final class UniversalUpdateGate implements UpdateGate {

    private UpdateNotifier notifier;

    @Override
    public void bind(JavaPlugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        if (notifier == null) {
            notifier = new UpdateNotifier(plugin);
        }
    }

    @Override
    public void checkNow(CommandSender sender) {
        UpdateNotifier active = notifier;
        if (active == null) {
            sender.sendMessage("update check: unavailable (update service not bound)");
            return;
        }
        active.checkNow(sender);
    }

    @Override
    public String stateLine() {
        UpdateNotifier active = notifier;
        return active == null ? "unavailable (update service not bound)" : active.stateLine();
    }

    @Override
    public void sendUpdateLink(CommandSender sender) {
        UpdateNotifier active = notifier;
        if (active == null) {
            sender.sendMessage("update check: unavailable (update service not bound)");
            return;
        }
        active.sendUpdateLink(sender);
    }

    @Override
    public void close() {
        UpdateNotifier active = notifier;
        notifier = null;
        if (active != null) {
            active.close();
        }
    }
}
