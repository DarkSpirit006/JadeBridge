package com.darkspirit69.jadebridge.bukkit;

import com.darkspirit69.jadebridge.compat.ArtifactKind;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Derivative-first, exact-coordinate parser with mandatory MC/Bukkit-version cross-checks. */
public final class BukkitCoordinateParser {
    private static final int MAX_IDENTITY_LENGTH = 512;
    private static final String MC = "([0-9]+\\.[0-9]+(?:\\.[0-9]+)?)";
    private static final String BUILD = "[0-9a-f]{7,40}(?:-[0-9a-f]{7,40})?";
    private static final Pattern SPIGOT_VERSION = Pattern.compile(
            "^git-Spigot-" + BUILD + " \\(MC: " + MC + "\\)$");
    private static final Pattern CRAFTBUKKIT_VERSION = Pattern.compile(
            "^git-CraftBukkit-" + BUILD + " \\(MC: " + MC + "\\)$");
    private static final Pattern BUKKIT_VERSION = Pattern.compile(
            "^" + MC + "-R0\\.[0-9]+-SNAPSHOT$");

    private BukkitCoordinateParser() {
    }

    public static ParseResult parse(ServerIdentity identity, int javaFeature) {
        if (javaFeature < 21) {
            return ParseResult.rejected("Java " + javaFeature
                    + " is below the Bukkit-family Java 21 floor; no adapter was loaded.");
        }
        if (identity == null || invalid(identity.serverName()) || invalid(identity.serverVersion())
                || invalid(identity.bukkitVersion())) {
            return ParseResult.rejected(
                    "Unknown or malformed Bukkit server identity; no adapter was loaded.");
        }
        String name = identity.serverName();
        String version = identity.serverVersion();
        String apiRevision = identity.bukkitVersion();

        // Derivatives come first: their strings may also contain Paper or Spigot markers.
        String combined = (name + ' ' + version).toLowerCase(Locale.ROOT);
        if (combined.contains("folia")) {
            return ineligible(RuntimePlatform.FOLIA);
        }
        if (combined.contains("purpur")) {
            return ineligible(RuntimePlatform.PURPUR);
        }
        if (combined.contains("paper")) {
            return ineligible(RuntimePlatform.PAPER);
        }

        RuntimePlatform family;
        Matcher versionMatch;
        if (("CraftBukkit".equals(name) || "Spigot".equals(name))
                && (versionMatch = SPIGOT_VERSION.matcher(version)).matches()) {
            family = RuntimePlatform.SPIGOT;
        } else if ("CraftBukkit".equals(name)
                && (versionMatch = CRAFTBUKKIT_VERSION.matcher(version)).matches()) {
            family = RuntimePlatform.CRAFTBUKKIT;
        } else {
            return ParseResult.rejected(
                    "Unknown or custom server identity '" + name + "' / '" + version
                            + "'; only exact official Spigot or CraftBukkit coordinates are eligible.");
        }

        Matcher apiMatch = BUKKIT_VERSION.matcher(apiRevision);
        if (!apiMatch.matches()) {
            return ParseResult.rejected("Unrecognized raw Bukkit API revision '" + apiRevision
                    + "'; expected an exact <MC>-R0.x-SNAPSHOT coordinate.");
        }
        String minecraftVersion = versionMatch.group(1);
        if (!minecraftVersion.equals(apiMatch.group(1))) {
            return ParseResult.rejected("Server MC version " + minecraftVersion
                    + " disagrees with Bukkit API revision '" + apiRevision + "'.");
        }
        return ParseResult.accepted(new ObservedCoordinate(
                ArtifactKind.BUKKIT_FAMILY, family, minecraftVersion, apiRevision, version, javaFeature));
    }

    private static boolean invalid(String value) {
        return value == null || value.isBlank() || value.length() > MAX_IDENTITY_LENGTH;
    }

    private static ParseResult ineligible(RuntimePlatform family) {
        return ParseResult.rejected("Ineligible " + family
                + " derivative for the Bukkit-family artifact; use a separately qualified artifact.");
    }

    public record ParseResult(ObservedCoordinate coordinate, String rejectionReason) {
        private ParseResult {
            if ((coordinate == null) == (rejectionReason == null)) {
                throw new IllegalArgumentException("Parse result must be exactly accepted or rejected");
            }
        }

        private static ParseResult accepted(ObservedCoordinate coordinate) {
            return new ParseResult(coordinate, null);
        }

        private static ParseResult rejected(String reason) {
            return new ParseResult(null, reason);
        }
    }
}
