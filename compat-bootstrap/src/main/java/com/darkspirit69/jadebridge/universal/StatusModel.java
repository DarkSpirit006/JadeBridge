package com.darkspirit69.jadebridge.universal;

import com.darkspirit69.jadebridge.compat.ArtifactKind;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.EvidenceItem;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.EvidenceStatus;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.RegistryEntry;
import com.darkspirit69.jadebridge.compat.PlatformSupportRegistry.SupportTuple;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Headless status model behind both the console text form and the chest GUI.
 *
 * <p>Every field is plain data injected by the caller; the works/doesn't-work
 * split is derived from the checked-in {@link PlatformSupportRegistry} evidence
 * row for the running (family, version) tuple plus the run-book's evidence
 * boundary — never from hardcoded claims. Unit tests exercise this model and
 * the console form; the GUI click-through itself is manual and labelled as such.
 */
public record StatusModel(
        String pluginName,
        String pluginVersion,
        String artifactFileName,
        String family,
        String minecraftVersion,
        String adapterLabel,
        String eraLabel,
        String updateState,
        int sessions,
        List<String> blockProviders,
        int blockProviderCount,
        List<String> entityProviders,
        int entityProviderCount,
        String debugState,
        long uptimeMillis,
        List<String> works,
        List<String> doesNotWork) {

    public StatusModel {
        Objects.requireNonNull(pluginName, "pluginName");
        Objects.requireNonNull(pluginVersion, "pluginVersion");
        Objects.requireNonNull(family, "family");
        Objects.requireNonNull(minecraftVersion, "minecraftVersion");
        Objects.requireNonNull(adapterLabel, "adapterLabel");
        Objects.requireNonNull(eraLabel, "eraLabel");
        Objects.requireNonNull(updateState, "updateState");
        works = List.copyOf(Objects.requireNonNull(works, "works"));
        doesNotWork = List.copyOf(Objects.requireNonNull(doesNotWork, "doesNotWork"));
        blockProviders = blockProviders == null ? null : List.copyOf(blockProviders);
        entityProviders = entityProviders == null ? null : List.copyOf(entityProviders);
    }

    /** Evidence split for one registry tuple: passed categories vs honest gaps. */
    public record EvidenceSplit(List<String> works, List<String> doesNotWork) {
        public EvidenceSplit {
            works = List.copyOf(works);
            doesNotWork = List.copyOf(doesNotWork);
        }
    }

    /**
     * Derives the works/doesn't-work split from the registry row matching the
     * tuple (each line cites its evidence reference) and the run-book evidence
     * boundary. Missing rows fail closed into the doesn't list.
     */
    public static EvidenceSplit evidenceSplit(RuntimePlatform family, String minecraftVersion) {
        List<String> works = new ArrayList<>();
        List<String> gaps = new ArrayList<>();
        RegistryEntry entry = findEntry(family, minecraftVersion);
        if (entry == null) {
            gaps.add("no registry row for " + family + " " + minecraftVersion
                    + " — default-denied (PlatformSupportRegistry)");
        } else {
            var evidence = entry.evidence();
            addCategory(works, gaps, "build", evidence.build());
            addCategory(works, gaps, "artifact", evidence.artifact());
            addCategory(works, gaps, "startup", evidence.startup());
            addCategory(works, gaps, "shutdown", evidence.shutdown());
            addCategory(works, gaps, "handshake", evidence.handshake());
            addCategory(works, gaps, "block/entity requests", evidence.requests());
            addCategory(works, gaps, "visible behavior", evidence.visibleBehavior());
            addCategory(works, gaps, "threading", evidence.threading());
        }
        gaps.add("visual rendering not verified (docs/JADE_CLIENT_VALIDATION.md, Evidence boundary)");
        gaps.add("Jade client not executed in CI — client-visible behavior stays unverified"
                + " (docs/JADE_CLIENT_VALIDATION.md, Evidence boundary)");
        return new EvidenceSplit(works, gaps);
    }

    private static void addCategory(List<String> works, List<String> gaps,
            String label, EvidenceItem item) {
        if (item.status() == EvidenceStatus.PASS) {
            works.add(label + ": " + item.reference());
        } else {
            gaps.add(label + " not verified (" + item.status() + ") — " + item.reference());
        }
    }

    private static RegistryEntry findEntry(RuntimePlatform family, String minecraftVersion) {
        if (family == null || minecraftVersion == null) {
            return null;
        }
        for (RegistryEntry entry : PlatformSupportRegistry.current().entries()) {
            SupportTuple tuple = entry.tuple();
            if (tuple.artifactKind() == ArtifactKind.PAPER_FAMILY
                    && tuple.family() == family
                    && tuple.minecraftVersion().equals(minecraftVersion)) {
                return entry;
            }
        }
        return null;
    }

    /** Console text form; the smoke gate greps the first line. */
    public List<String> consoleLines() {
        List<String> lines = new ArrayList<>();
        lines.add(pluginName + " " + pluginVersion + " — Minecraft " + minecraftVersion
                + " / " + family + " (adapter " + adapterLabel + ")");
        lines.add("era: " + eraLabel);
        lines.add("sessions (Jade handshake): "
                + (sessions >= 0 ? Integer.toString(sessions) : "not tracked on this era"));
        lines.add(providerLine("block", blockProviderCount, blockProviders));
        lines.add(providerLine("entity", entityProviderCount, entityProviders));
        lines.add("update: " + updateState);
        lines.add("debug: " + (debugState == null ? "not tracked on this era" : debugState));
        lines.add("uptime: " + formatUptime(uptimeMillis));
        lines.add("works (evidence-backed):");
        for (String line : works) {
            lines.add("  + " + line);
        }
        lines.add("doesn't work / not verified:");
        for (String line : doesNotWork) {
            lines.add("  - " + line);
        }
        return lines;
    }

    public static String providerLine(String kind, int count, List<String> advertised) {
        if (count < 0 && advertised == null) {
            return "providers (" + kind + "): not tracked on this era";
        }
        StringBuilder line = new StringBuilder("providers (" + kind + "): ");
        line.append(count >= 0 ? count : (advertised == null ? "?" : advertised.size()))
                .append(" registered");
        if (advertised != null) {
            line.append(", ").append(advertised.size()).append(" advertised: [")
                    .append(String.join(", ", advertised)).append(']');
        }
        return line.toString();
    }

    public static String formatUptime(long millis) {
        long totalSeconds = Math.max(0, millis) / 1000;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) {
            return hours + "h " + minutes + "m";
        }
        if (minutes > 0) {
            return minutes + "m " + seconds + "s";
        }
        return seconds + "s";
    }

    /** First line of the text form — the console-command smoke gate greps this. */
    public String headline() {
        return consoleLines().get(0);
    }

    /** Inventory title (legacy String-title surface; per-era renderers may map it). */
    public String title() {
        return pluginName + " " + pluginVersion;
    }

    /** Short artifact line for the GUI: file name, with the sha honestly deferred to CI. */
    public String artifactLine() {
        String file = artifactFileName == null ? "JadeBridge-universal.jar" : artifactFileName;
        return file + " (sha256 recorded in the CI run summary)";
    }

    /** One-line family/version tuple, e.g. {@code PAPER 1.21.1}. */
    public String tupleLine() {
        return family.toUpperCase(Locale.ROOT) + " " + minecraftVersion;
    }
}
