package com.darkspirit69.jadebridge.bukkit;

import com.darkspirit69.jadebridge.compat.ArtifactConflictGuard;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.command.CommandSender;

/**
 * JVM-only CI probe. It starts no server and makes no runtime compatibility claim.
 * It proves both sides of the B3 selector: unqualified coordinates (spigot 26.3,
 * craftbukkit 26.1.2, purpur 26.4, legacy rows) still fail closed, while the two
 * registered 26.4 tuples pass selection and perform lifecycle-only activation with
 * no server or Jade client involved.
 */
public final class BukkitRejectionProbe {
    private static final String SYNTHETIC_BUILD_ID = "0123456789abcdef0123456789abcdef01234567";
    private static final String MODERN_SPIGOT_VERSION = "4678-Spigot-5a3158f-c0953e4 (MC: 26.4)";
    private static final String MODERN_CRAFTBUKKIT_VERSION = "4678-Bukkit-c0953e4 (MC: 26.4)";

    private BukkitRejectionProbe() {
    }

    public static void main(String[] args) {
        List<String> lines = new ArrayList<>();
        lines.add("JadeBridge B1/B3 JVM-only Bukkit probes (no server started; no runtime/client claim)");
        lines.add("B3 registered tuples (lifecycle-level only): spigot 26.4 and craftbukkit 26.4");
        lines.add("B3 pass-2b input still required: matching Jade 26.4 client artifact, version/commit, and SHA-256");
        lines.add("Evidence boundary: synthetic identities test parser/detection/selector/bootstrap paths only.");

        // Default-deny: unqualified coordinates still fail closed at the selector.
        probeCoordinateSelection(lines, "unqualified 26.3 Spigot coordinate",
                new ServerIdentity("Spigot", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 26.3)",
                        "26.3-R0.1-SNAPSHOT"), 25);
        probeCoordinateSelection(lines, "unqualified 26.1.2 CraftBukkit coordinate",
                new ServerIdentity("CraftBukkit", "git-CraftBukkit-" + SYNTHETIC_BUILD_ID + " (MC: 26.1.2)",
                        "26.1.2-R0.1-SNAPSHOT"), 25);
        probeCoordinateSelection(lines, "unqualified 26.3 modern-form Spigot coordinate",
                new ServerIdentity("Spigot", "4678-Spigot-5a3158f-c0953e4 (MC: 26.3)",
                        "26.3-R0.1-SNAPSHOT"), 25);
        probeCoordinateSelection(lines, "unqualified 1.21.11 legacy Spigot coordinate",
                new ServerIdentity("Spigot", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                        "1.21.11-R0.2-SNAPSHOT"), 21);

        probeIdentity(lines, "unknown identity",
                new ServerIdentity("UnknownServer", "custom build", "unknown"), "Unknown or custom");
        probeIdentity(lines, "Purpur derivative",
                new ServerIdentity("Purpur", "Purpur (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"),
                "Ineligible PURPUR");
        probeIdentity(lines, "Purpur 26.4 derivative",
                new ServerIdentity("Purpur", "Purpur 26.4 (MC: 26.4)", "26.4-R0.1-SNAPSHOT"),
                "Ineligible PURPUR");
        probeIdentity(lines, "Paper derivative",
                new ServerIdentity("Paper", "Paper (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"),
                "Ineligible PAPER");
        probeIdentity(lines, "official-format Spigot coordinate (synthetic build ID)",
                new ServerIdentity("Spigot", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                        "1.21.11-R0.2-SNAPSHOT"), "No qualified Bukkit-family adapter");
        probeIdentity(lines, "official-format CraftBukkit coordinate (synthetic build ID)",
                new ServerIdentity("CraftBukkit", "git-CraftBukkit-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                        "1.21.11-R0.2-SNAPSHOT"), "No qualified Bukkit-family adapter");
        probeIdentity(lines, "Spigot identity without org.spigotmc classes",
                new ServerIdentity("Spigot", MODERN_SPIGOT_VERSION, "26.4-R0.1-SNAPSHOT"),
                "Family cross-check failed for Spigot identity", false);

        // The two registered tuples pass selection and activate lifecycle-only.
        probeActivation(lines, "spigot 26.4 modern identity",
                new ServerIdentity("Spigot", MODERN_SPIGOT_VERSION, "26.4-R0.1-SNAPSHOT"), true);
        probeActivation(lines, "craftbukkit 26.4 modern identity",
                new ServerIdentity("CraftBukkit", MODERN_CRAFTBUKKIT_VERSION, "26.4-R0.1-SNAPSHOT"), false);
        probeActivation(lines, "spigot 26.4 legacy identity",
                new ServerIdentity("Spigot", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 26.4)",
                        "26.4-R0.1-SNAPSHOT"), true);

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
        require(BukkitAdapterSelector.registeredAdapterCount() == 2, "two qualified B3 adapter tuples");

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
        probeIdentity(lines, label, identity, expected, identity.serverName().equals("Spigot"));
    }

    private static void probeIdentity(List<String> lines, String label, ServerIdentity identity,
            String expected, boolean spigotClasses) {
        ProbeFacade facade = new ProbeFacade(identity);
        facade.serverClasses = spigotClasses;
        BukkitBootstrap bootstrap = new BukkitBootstrap(facade);
        bootstrap.enable(identity.bukkitVersion().startsWith("26.") ? 25 : 21);
        require(facade.disabled, label + " disables plugin");
        require(!bootstrap.active(), label + " stays inactive");
        require(bootstrap.rejectionReason().contains(expected), label + " reason contains " + expected);
        require(facade.scheduledTasks == 0, label + " schedules no work");
        require(facade.registeredIncoming.isEmpty() && facade.registeredOutgoing.isEmpty(),
                label + " registers no channels");
        lines.add("PASS " + label + " -> " + bootstrap.rejectionReason());
    }

    private static void probeActivation(List<String> lines, String label,
            ServerIdentity identity, boolean spigotClasses) {
        var parsed = BukkitCoordinateParser.parse(identity, 25);
        require(parsed.coordinate() != null, label + " parses as an exact official coordinate");
        var selection = BukkitAdapterSelector.select(parsed.coordinate());
        require(selection.registration() != null, label + " selects the registered tuple");

        ProbeFacade facade = new ProbeFacade(identity);
        facade.serverClasses = spigotClasses;
        BukkitBootstrap bootstrap = new BukkitBootstrap(facade);
        bootstrap.enable(25);
        require(!facade.disabled && bootstrap.active(), label + " activates without disabling");
        require(facade.registeredIncoming.size() == 3 && facade.registeredOutgoing.size() == 2,
                label + " holds the five Jade channels");
        require(facade.messages.stream().anyMatch(line ->
                line.contains("Experimental JadeBridge adapter active for Minecraft 26.4")), label
                + " logs the activation marker");
        require(facade.messages.stream().anyMatch(line ->
                line.contains("Jade adapter registered: lifecycle evidence only")), label
                + " logs the adapter-registered line");
        require(facade.messages.stream().anyMatch(line ->
                line.contains("Jade channels registered: jade:client_handshake")), label
                + " logs the channel-registration evidence");
        require(facade.scheduledTasks == 0, label + " schedules no work");
        bootstrap.deactivate();
        require(facade.registeredIncoming.isEmpty() && facade.registeredOutgoing.isEmpty(),
                label + " releases the channels on shutdown");
        lines.add("PASS activation " + label + " -> lifecycle-only, 5 channels, no client claim");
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
        boolean serverClasses;
        int scheduledTasks;
        final List<String> messages = new ArrayList<>();
        final List<String> registeredIncoming = new ArrayList<>();
        final List<String> registeredOutgoing = new ArrayList<>();

        ProbeFacade(ServerIdentity identity) {
            this.identity = identity;
            logger.setFilter(record -> {
                messages.add(record.getMessage());
                return false;
            });
        }

        @Override public String serverName() { return identity.serverName(); }
        @Override public String serverVersion() { return identity.serverVersion(); }
        @Override public String bukkitVersion() { return identity.bukkitVersion(); }
        @Override public String pluginVersion() { return "probe"; }
        @Override public Logger logger() { return logger; }
        @Override public boolean isPluginInstalled(String name) { return installed.contains(name); }
        @Override public void disableSelf() { disabled = true; }
        @Override public boolean serverClassPresent(String className) {
            return serverClasses && BukkitBootstrap.SPIGOT_MARKER_CLASS.equals(className);
        }
        @Override public void registerJadeChannels(List<String> incoming, List<String> outgoing) {
            registeredIncoming.addAll(incoming);
            registeredOutgoing.addAll(outgoing);
        }
        @Override public void unregisterJadeChannels(List<String> incoming, List<String> outgoing) {
            registeredIncoming.clear();
            registeredOutgoing.clear();
        }
        @Override public boolean isPrimaryThread() { return true; }
        @Override public void runSync(Runnable task) { scheduledTasks++; }
        @Override public void runAsync(Runnable task) { scheduledTasks++; }
        @Override public boolean hasPermission(CommandSender sender, String permission) { return false; }
        @Override public void sendPlain(CommandSender sender, String message) { }
    }
}
