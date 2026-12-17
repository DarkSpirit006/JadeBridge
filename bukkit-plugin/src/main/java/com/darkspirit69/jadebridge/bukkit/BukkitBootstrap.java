package com.darkspirit69.jadebridge.bukkit;


import com.darkspirit69.jadebridge.compat.ArtifactConflictGuard;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.bukkit.command.CommandSender;

/**
 * Fail-closed B1/B3 controller. Every enable path either denies before channel or adapter
 * initialization, or - only for an exactly registered coordinate that also passes the
 * {@code org.spigotmc.*} family cross-check - performs the lifecycle-only activation:
 * the five Jade plugin-message channels are held and three activation evidence lines are
 * logged. No provider, handshake, or client behavior exists on this path.
 */
final class BukkitBootstrap {
    private static final List<String> SUBCOMMANDS = List.of("status", "providers", "reload", "update", "debug");

    /** Spigot-only marker class; present on Spigot servers, absent on CraftBukkit servers. */
    static final String SPIGOT_MARKER_CLASS = "org.spigotmc.SpigotConfig";
    /** Mirrors the five JadeProtocol channel names of the Paper-family artifact. */
    static final List<String> JADE_INCOMING_CHANNELS = List.of(
            "jade:client_handshake", "jade:request_block", "jade:request_entity");
    static final List<String> JADE_OUTGOING_CHANNELS = List.of(
            "jade:server_handshake", "jade:receive_data");
    static final String CHANNEL_EVIDENCE_PREFIX = "Jade channels registered: ";
    static final String ACTIVE_MARKER_PREFIX = "Experimental JadeBridge adapter active for Minecraft ";

    private final PlatformFacade facade;
    private String rejectionReason = "The Bukkit-family identity probe has not completed.";
    private boolean active;
    private String activeCoordinate;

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

        // Defense-in-depth family detection: the name-declared family must agree with the
        // running server's org.spigotmc.* class presence; any mismatch fails closed.
        String crossCheck = familyCrossCheck(parsed.coordinate().family(), facade);
        if (crossCheck != null) {
            reject(crossCheck);
            return;
        }

        BukkitAdapterSelector.Selection selection = BukkitAdapterSelector.select(parsed.coordinate());
        if (selection.registration() == null) {
            reject(selection.rejectionReason());
            return;
        }
        activate(parsed.coordinate());
    }

    /**
     * Cross-checks the name-derived family against Spigot's marker classes. SPIGOT requires
     * {@code org.spigotmc.SpigotConfig} to be present; CRAFTBUKKIT requires it to be absent.
     * Returns null when the cross-check passes, otherwise the fail-closed denial reason.
     */
    static String familyCrossCheck(RuntimePlatform family, PlatformFacade facade) {
        Objects.requireNonNull(family, "family");
        Objects.requireNonNull(facade, "facade");
        boolean markerPresent = facade.serverClassPresent(SPIGOT_MARKER_CLASS);
        if (family == RuntimePlatform.SPIGOT && !markerPresent) {
            return "Family cross-check failed for Spigot identity: org.spigotmc server classes are"
                    + " absent; no adapter was loaded.";
        }
        if (family == RuntimePlatform.CRAFTBUKKIT && markerPresent) {
            return "Family cross-check failed for CraftBukkit identity: unexpected org.spigotmc"
                    + " server classes; no adapter was loaded.";
        }
        return null;
    }

    /** Lifecycle-only activation: hold the Jade channels and emit the evidence lines. */
    private void activate(ObservedCoordinate coordinate) {
        facade.registerJadeChannels(JADE_INCOMING_CHANNELS, JADE_OUTGOING_CHANNELS);
        active = true;
        activeCoordinate = coordinate.minecraftVersion() + " on " + coordinate.family().name();
        rejectionReason = "Lifecycle-only activation at " + coordinate.family()
                + " Minecraft " + coordinate.minecraftVersion() + ".";
        String displayName = coordinate.family() == RuntimePlatform.SPIGOT ? "Spigot" : "CraftBukkit";
        facade.logger().info(ACTIVE_MARKER_PREFIX + coordinate.minecraftVersion()
                + " on " + coordinate.family().name());
        facade.logger().info(displayName + " " + coordinate.minecraftVersion()
                + " Jade adapter registered: lifecycle evidence only; no Jade-client verification");
        facade.logger().info(CHANNEL_EVIDENCE_PREFIX
                + String.join(", ", JADE_INCOMING_CHANNELS) + ", "
                + String.join(", ", JADE_OUTGOING_CHANNELS));
    }

    /** Unregisters the held channels on plugin shutdown; a no-op when not active. */
    void deactivate() {
        if (!active) {
            return;
        }
        active = false;
        activeCoordinate = null;
        facade.unregisterJadeChannels(JADE_INCOMING_CHANNELS, JADE_OUTGOING_CHANNELS);
        facade.logger().info("Experimental JadeBridge adapter shutdown completed.");
    }

    boolean active() {
        return active;
    }

    String activeCoordinate() {
        return activeCoordinate;
    }

    boolean onCommand(CommandSender sender, String[] args) {
        Objects.requireNonNull(sender, "sender");
        if (!facade.hasPermission(sender, "jadebridge.admin")) {
            facade.sendPlain(sender, "You do not have permission to use this command.");
            return true;
        }
        String subcommand = args == null || args.length == 0
                ? "status" : args[0].toLowerCase(Locale.ROOT);
        if (active) {
            String message = switch (subcommand) {
                case "status" -> "JadeBridgeBukkit " + facade.pluginVersion()
                        + " (active, lifecycle-only): Minecraft " + activeCoordinate;
                case "providers" -> "Lifecycle-only activation; no Jade providers are registered.";
                case "reload" -> "Reload is unavailable during lifecycle-only activation.";
                case "update" -> "No compatible Bukkit-family release channel is configured.";
                case "debug" -> "Debug logging is unavailable during lifecycle-only activation.";
                default -> "Usage: /jadebridge <status|providers|reload|update|debug>";
            };
            facade.sendPlain(sender, message);
            return true;
        }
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
