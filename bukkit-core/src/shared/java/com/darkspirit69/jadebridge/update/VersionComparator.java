package com.darkspirit69.jadebridge.update;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses and compares JadeBridge semantic plugin versions ({@code MAJOR.MINOR.PATCH}),
 * ignoring Modrinth {@code +mc<MINECRAFT_VERSION>} build metadata for precedence while
 * rejecting malformed or mismatched metadata suffixes. The project's own prerelease
 * convention ({@code MAJOR.MINOR.PATCH-pre.N}, e.g. {@code 2.0.0-pre.1}) parses and
 * orders below its release ({@code 2.0.0-pre.1 < 2.0.0}); other prerelease tags
 * ({@code -beta}, {@code -rc}, ...) stay rejected.
 */
public final class VersionComparator {

    private static final Pattern SEMVER_WITH_OPTIONAL_MC = Pattern.compile(
            "^(\\d+)\\.(\\d+)\\.(\\d+)(?:-(pre\\.(\\d+)))?"
                    + "(?:\\+mc([0-9]+\\.[0-9]+(?:\\.[0-9]+)?))?$");
    private static final Pattern EXACT_MC_VERSION = Pattern.compile(
            "^[0-9]+\\.[0-9]+(?:\\.[0-9]+)?$");

    public record ParsedVersion(int major, int minor, int patch, String normalized,
            String minecraftBuildMetadata, String prerelease) {
    }

    public ParsedVersion parse(String version) {
        if (version == null) {
            return null;
        }
        String trimmed = version.trim();
        if (trimmed.startsWith("v") || trimmed.startsWith("V")) {
            trimmed = trimmed.substring(1);
        }
        Matcher matcher = SEMVER_WITH_OPTIONAL_MC.matcher(trimmed);
        if (!matcher.matches()) {
            return null;
        }
        try {
            int major = Integer.parseInt(matcher.group(1));
            int minor = Integer.parseInt(matcher.group(2));
            int patch = Integer.parseInt(matcher.group(3));
            String prerelease = matcher.group(4);
            String normalized = major + "." + minor + "." + patch
                    + (prerelease == null ? "" : "-" + prerelease);
            return new ParsedVersion(major, minor, patch, normalized, matcher.group(6), prerelease);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public String normalize(String version) {
        ParsedVersion parsed = parse(version);
        return parsed == null ? null : parsed.normalized();
    }

    /**
     * Normalizes a Modrinth {@code version_number} for an exact Minecraft version:
     * accepts {@code X.Y.Z+mc<exactMc>} or legacy {@code X.Y.Z} without build metadata,
     * and rejects any {@code +mc...} metadata targeting a different Minecraft version.
     */
    public String normalizeForMinecraft(String version, String expectedMinecraftVersion) {
        if (!isValidMinecraftVersion(expectedMinecraftVersion)) {
            return null;
        }
        ParsedVersion parsed = parse(version);
        if (parsed == null) {
            return null;
        }
        String mcMeta = parsed.minecraftBuildMetadata();
        if (mcMeta != null && !expectedMinecraftVersion.equals(mcMeta)) {
            return null;
        }
        return parsed.normalized();
    }

    public boolean isValidMinecraftVersion(String minecraftVersion) {
        return minecraftVersion != null && EXACT_MC_VERSION.matcher(minecraftVersion).matches();
    }

    public boolean isNewer(String candidate, String current) {
        ParsedVersion parsedCandidate = parse(candidate);
        ParsedVersion parsedCurrent = parse(current);
        if (parsedCandidate == null || parsedCurrent == null) {
            return false;
        }
        if (parsedCandidate.major() != parsedCurrent.major()) {
            return parsedCandidate.major() > parsedCurrent.major();
        }
        if (parsedCandidate.minor() != parsedCurrent.minor()) {
            return parsedCandidate.minor() > parsedCurrent.minor();
        }
        if (parsedCandidate.patch() != parsedCurrent.patch()) {
            return parsedCandidate.patch() > parsedCurrent.patch();
        }
        return isPrereleaseNewer(parsedCandidate.prerelease(), parsedCurrent.prerelease());
    }

    /**
     * Equal release core: a release outranks its own prerelease, and two
     * prereleases order by their {@code pre.N} number ({@code pre.1 < pre.2}).
     */
    private static boolean isPrereleaseNewer(String candidate, String current) {
        if (candidate == null) {
            return current != null;
        }
        if (current == null) {
            return false;
        }
        return prereleaseNumber(candidate) > prereleaseNumber(current);
    }

    private static int prereleaseNumber(String prerelease) {
        int dot = prerelease.indexOf('.');
        if (dot < 0) {
            return -1;
        }
        try {
            return Integer.parseInt(prerelease.substring(dot + 1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public int countVersionsBehind(Iterable<String> releases, String current, String latest) {
        if (releases == null || !isNewer(latest, current)) {
            return 0;
        }
        Set<String> distinctNewer = new LinkedHashSet<>();
        for (String release : releases) {
            String normalized = normalize(release);
            if (normalized != null && isNewer(normalized, current) && !isNewer(normalized, latest)) {
                distinctNewer.add(normalized);
            }
        }
        return Math.max(distinctNewer.size(), 1);
    }
}
