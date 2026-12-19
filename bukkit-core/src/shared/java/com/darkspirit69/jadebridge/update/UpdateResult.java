package com.darkspirit69.jadebridge.update;

import java.util.List;
import java.util.Objects;

/**
 * Immutable result of a compatibility-aware Modrinth release lookup for one
 * exact server Minecraft version.
 */
public record UpdateResult(
        Status status,
        String supportedMinecraftVersion,
        String latestVersion,
        List<String> releaseVersions,
        String modrinthVersionId,
        String primaryJarFilename,
        String downloadUrl,
        String versionPageUrl) {

    public enum Status {
        RELEASE_FOUND,
        NO_COMPATIBLE_RELEASE,
        UNSUPPORTED_MINECRAFT,
        CHECK_FAILED
    }

    public UpdateResult {
        Objects.requireNonNull(status, "status");
        releaseVersions = releaseVersions == null ? List.of() : List.copyOf(releaseVersions);
    }

    public static UpdateResult releaseFound(
            String supportedMinecraftVersion,
            String latestVersion,
            List<String> releaseVersions,
            String modrinthVersionId,
            String primaryJarFilename,
            String downloadUrl,
            String versionPageUrl) {
        return new UpdateResult(
                Status.RELEASE_FOUND,
                Objects.requireNonNull(supportedMinecraftVersion, "supportedMinecraftVersion"),
                Objects.requireNonNull(latestVersion, "latestVersion"),
                releaseVersions,
                Objects.requireNonNull(modrinthVersionId, "modrinthVersionId"),
                Objects.requireNonNull(primaryJarFilename, "primaryJarFilename"),
                Objects.requireNonNull(downloadUrl, "downloadUrl"),
                Objects.requireNonNull(versionPageUrl, "versionPageUrl"));
    }

    public static UpdateResult noCompatibleRelease(String supportedMinecraftVersion) {
        return new UpdateResult(
                Status.NO_COMPATIBLE_RELEASE,
                Objects.requireNonNull(supportedMinecraftVersion, "supportedMinecraftVersion"),
                null,
                List.of(),
                null,
                null,
                null,
                null);
    }

    public static UpdateResult unsupportedMinecraft(String minecraftVersion) {
        return new UpdateResult(
                Status.UNSUPPORTED_MINECRAFT,
                minecraftVersion,
                null,
                List.of(),
                null,
                null,
                null,
                null);
    }

    public static UpdateResult checkFailed(String supportedMinecraftVersion) {
        return new UpdateResult(
                Status.CHECK_FAILED,
                supportedMinecraftVersion,
                null,
                List.of(),
                null,
                null,
                null,
                null);
    }

    public boolean hasRelease() {
        return status == Status.RELEASE_FOUND && latestVersion != null;
    }

    /**
     * Returns true when this result reflects a definitive answer from Modrinth
     * (found a compatible release or confirmed none exists yet) rather than a
     * transient check failure.
     */
    public boolean isCacheableSuccess() {
        return status == Status.RELEASE_FOUND || status == Status.NO_COMPATIBLE_RELEASE;
    }
}
