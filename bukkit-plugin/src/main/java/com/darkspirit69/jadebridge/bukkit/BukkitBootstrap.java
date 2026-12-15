package com.darkspirit69.jadebridge.bukkit;


import com.darkspirit69.jadebridge.compat.ArtifactConflictGuard;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.bukkit.command.CommandSender;

/** Fail-closed B1 controller. Every enable path rejects before channel or adapter initialization. */
final class BukkitBootstrap {
    private static final List<String> SUBCOMMANDS = List.of("status", "providers", "reload", "update", "debug");

    private final PlatformFacade facade;
    private String rejectionReason = "The Bukkit-family identity probe has not completed.";

    BukkitBootstrap(PlatformFacade facade) {
        this.facade = Objects.requireNonNull(facade, "facade");
    }

    void enable(int javaFeature) {
        String conflict = ArtifactConflictGuard.bukkitEntryRejection(facade::isPluginInstalled);
        if (conflict != null) {
            reject(conflict);
            return;
        }

        ServerIdentity identity = new ServerIdentity(
                facade.serverName(), facade.serverVersion(), facade.bukkitVersion());
        BukkitCoordinateParser.ParseResult parsed = BukkitCoordinateParser.parse(identity, javaFeature);
        if (parsed.coordinate() == null) {
            reject(parsed.rejectionReason());
            return;
        }

        BukkitAdapterSelector.Selection selection = BukkitAdapterSelector.select(parsed.coordinate());
        if (selection.registration() == null) {
            reject(selection.rejectionReason());
            return;
        }
        // Defensive fail-close: B1 has no adapter loader even if a future map edit is incomplete.
        reject("B1 has no Bukkit-family adapter loader; the selected coordinate was not activated.");
    }

    boolean onCommand(CommandSender sender, String[] args) {
        Objects.requireNonNull(sender, "sender");
        if (!facade.hasPermission(sender, "jadebridge.admin")) {
            facade.sendPlain(sender, "You do not have permission to use this command.");
            return true;
        }
        String subcommand = args == null || args.length == 0
                ? "status" : args[0].toLowerCase(Locale.ROOT);
        String message = switch (subcommand) {
            case "status" -> "JadeBridgeBukkit " + facade.pluginVersion()
                    + " (experimental skeleton, inactive): " + rejectionReason;
            case "providers" -> "No Bukkit-family adapter is active; no providers are registered.";
            case "reload" -> "Reload is unavailable until an exact Bukkit-family adapter is qualified.";
            case "update" -> "No compatible Bukkit-family release channel is configured.";
            case "debug" -> "Debug logging is unavailable while the Bukkit-family skeleton is inactive.";
            default -> "Usage: /jadebridge <status|providers|reload|update|debug>";
        };
        facade.sendPlain(sender, message);
        return true;
    }

    List<String> tabComplete(CommandSender sender, String[] args) {
        if (!facade.hasPermission(sender, "jadebridge.admin") || args == null || args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return SUBCOMMANDS.stream().filter(candidate -> candidate.startsWith(prefix)).toList();
    }

    String rejectionReason() {
        return rejectionReason;
    }

    private void reject(String reason) {
        rejectionReason = reason;
        facade.logger().severe("[JadeBridgeBukkit] " + reason);
        facade.disableSelf();
    }
}
