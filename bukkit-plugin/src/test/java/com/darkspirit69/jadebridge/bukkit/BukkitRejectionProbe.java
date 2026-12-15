package com.darkspirit69.jadebridge.bukkit;

import com.darkspirit69.jadebridge.compat.ArtifactConflictGuard;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.command.CommandSender;

/** JVM-only CI probe. It starts no server and makes no runtime compatibility claim. */
public final class BukkitRejectionProbe {
    private static final String SYNTHETIC_BUILD_ID = "0123456789abcdef0123456789abcdef01234567";

    private BukkitRejectionProbe() {
    }

    public static void main(String[] args) {
        List<String> lines = new ArrayList<>();
        lines.add("JadeBridge B1/B2-prep JVM-only Bukkit probes (no server started; no runtime/client claim)");
        lines.add("B2 inputs required before real qualification (none are supplied or verified by this probe):");
        lines.add("  - Spigot 26.4 executable JAR + SHA-256");
        lines.add("  - CraftBukkit 26.4 executable JAR + SHA-256");
        lines.add("  - BuildTools plus exact BuildData, Bukkit, CraftBukkit, and Spigot revisions");
        lines.add("  - Java 25 JDK/runtime identity and hash");
        lines.add("  - Later: matching Jade 26.4 client artifact, version/commit, and SHA-256");
        lines.add("Evidence boundary: synthetic identities test parser/selector/bootstrap denial only.");

        probeCoordinateSelection(lines, "unknown/unqualified 26.4 Spigot coordinate",
                new ServerIdentity("CraftBukkit", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 26.4)",
                        "26.4-R0.1-SNAPSHOT"), 25);
        probeCoordinateSelection(lines, "unknown/unqualified 26.4 CraftBukkit coordinate",
                new ServerIdentity("CraftBukkit", "git-CraftBukkit-" + SYNTHETIC_BUILD_ID + " (MC: 26.4)",
                        "26.4-R0.1-SNAPSHOT"), 25);

        probeIdentity(lines, "unknown identity",
                new ServerIdentity("UnknownServer", "custom build", "unknown"), "Unknown or custom");
        probeIdentity(lines, "Purpur derivative",
                new ServerIdentity("Purpur", "Purpur (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"),
                "Ineligible PURPUR");
        probeIdentity(lines, "Paper derivative",
                new ServerIdentity("Paper", "Paper (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"),
                "Ineligible PAPER");
        probeIdentity(lines, "official-format Spigot coordinate (synthetic build ID)",
                new ServerIdentity("CraftBukkit", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                        "1.21.11-R0.2-SNAPSHOT"), "No qualified Bukkit-family adapter");
        probeIdentity(lines, "official-format CraftBukkit coordinate (synthetic build ID)",
                new ServerIdentity("CraftBukkit", "git-CraftBukkit-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                        "1.21.11-R0.2-SNAPSHOT"), "No qualified Bukkit-family adapter");

        for (String paperName : ArtifactConflictGuard.PAPER_PLUGIN_NAMES) {
            ProbeFacade facade = new ProbeFacade(new ServerIdentity("Unknown", "unknown", "unknown"));
            facade.installed = Set.of(paperName);
            BukkitBootstrap bootstrap = new BukkitBootstrap(facade);
            bootstrap.enable(21);
            require(facade.disabled && bootstrap.rejectionReason().contains(paperName),
                    "Bukkit -> " + paperName + " conflict guard");
            lines.add("PASS Bukkit-entry conflict guard rejects installed " + paperName);
        }

        String paperRejection = ArtifactConflictGuard.paperEntryRejection(
                ArtifactConflictGuard.BUKKIT_PLUGIN_NAME::equals);
        require(paperRejection != null && paperRejection.contains(ArtifactConflictGuard.BUKKIT_PLUGIN_NAME),
                "Paper -> Bukkit conflict guard");
        lines.add("PASS Paper-entry conflict guard rejects installed JadeBridgeBukkit");
        require(ArtifactConflictGuard.paperEntryRejection(name -> false) == null,
                "Paper lane without conflict");
        lines.add("PASS Paper-entry guard permits an installation without JadeBridgeBukkit");
        lines.add("PASS static qualified Bukkit adapter count = " + BukkitAdapterSelector.registeredAdapterCount());
        require(BukkitAdapterSelector.registeredAdapterCount() == 0, "empty B1 adapter map");

        System.out.print(String.join(System.lineSeparator(), lines) + System.lineSeparator());
        System.out.flush();
    }

    private static void probeCoordinateSelection(List<String> lines, String label,
            ServerIdentity identity, int javaFeature) {
        var parsed = BukkitCoordinateParser.parse(identity, javaFeature);
        require(parsed.coordinate() != null, label + " parses as an exact official coordinate");
        var selection = BukkitAdapterSelector.select(parsed.coordinate());
        require(selection.registration() == null && selection.rejectionReason()
                .contains("No qualified Bukkit-family adapter"), label + " selects no adapter");
        lines.add("PASS coordinate selection " + label + " -> no adapter: " + selection.rejectionReason());
    }

    private static void probeIdentity(List<String> lines, String label, ServerIdentity identity, String expected) {
        ProbeFacade facade = new ProbeFacade(identity);
        BukkitBootstrap bootstrap = new BukkitBootstrap(facade);
        bootstrap.enable(21);
        require(facade.disabled, label + " disables plugin");
        require(bootstrap.rejectionReason().contains(expected), label + " reason contains " + expected);
        require(facade.scheduledTasks == 0, label + " schedules no work");
        lines.add("PASS " + label + " -> " + bootstrap.rejectionReason());
    }

    private static void require(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError("Probe failed: " + label);
        }
    }

    static final class ProbeFacade implements PlatformFacade {
        private final ServerIdentity identity;
        private final Logger logger = Logger.getAnonymousLogger();
        private Set<String> installed = Set.of();
        boolean disabled;
        int scheduledTasks;

        ProbeFacade(ServerIdentity identity) {
            this.identity = identity;
            logger.setFilter(record -> false);
        }

        @Override public String serverName() { return identity.serverName(); }
        @Override public String serverVersion() { return identity.serverVersion(); }
        @Override public String bukkitVersion() { return identity.bukkitVersion(); }
        @Override public String pluginVersion() { return "probe"; }
        @Override public Logger logger() { return logger; }
        @Override public boolean isPluginInstalled(String name) { return installed.contains(name); }
        @Override public void disableSelf() { disabled = true; }
        @Override public boolean isPrimaryThread() { return true; }
        @Override public void runSync(Runnable task) { scheduledTasks++; }
        @Override public void runAsync(Runnable task) { scheduledTasks++; }
        @Override public boolean hasPermission(CommandSender sender, String permission) { return false; }
        @Override public void sendPlain(CommandSender sender, String message) { }
    }
}
