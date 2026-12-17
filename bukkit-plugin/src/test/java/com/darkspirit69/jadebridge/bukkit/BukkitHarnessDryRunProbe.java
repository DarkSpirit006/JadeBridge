package com.darkspirit69.jadebridge.bukkit;

import com.darkspirit69.jadebridge.compat.ArtifactKind;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.util.List;

/**
 * Shell-driven, JDK-25-hosted dry-run of Bukkit coordinate selection without a server or
 * JavaPlugin loader. The expected adapter state is declared by {@code jadebridge.probe.expect}:
 * {@code active} for the two registered 26.4 tuples (selection + lifecycle activation) and
 * {@code disabled} for unqualified coordinates (default-deny still holds).
 */
public final class BukkitHarnessDryRunProbe {
    private static final String SYNTHETIC_BUILD_ID = "0123456789abcdef0123456789abcdef01234567";

    private BukkitHarnessDryRunProbe() {
    }

    public static void main(String[] args) {
        String requested = System.getProperty("jadebridge.probe.platform", "all");
        String minecraft = System.getProperty("jadebridge.probe.minecraft", "26.4");
        int expectedJava = Integer.parseInt(System.getProperty("jadebridge.probe.java", "25"));
        String expect = System.getProperty("jadebridge.probe.expect", "disabled");
        if (!expect.equals("active") && !expect.equals("disabled")) {
            throw new AssertionError("jadebridge.probe.expect must be active or disabled");
        }
        require(Runtime.version().feature() == expectedJava,
                "probe host Java must equal EXPECTED_JAVA=" + expectedJava);
        List<String> platforms = switch (requested) {
            case "all" -> List.of("spigot", "craftbukkit");
            case "spigot", "craftbukkit" -> List.of(requested);
            default -> throw new AssertionError("Unsupported dry-run SERVER_PLATFORM: " + requested);
        };
        System.out.println("JVM-only Bukkit harness dry-run: synthetic official identity; no server/EULA/world/client");
        for (String platform : platforms) {
            run(platform, minecraft, expectedJava, expect);
        }
        System.out.flush();
    }

    private static void run(String platform, String minecraft, int javaFeature, String expect) {
        RuntimePlatform expectedFamily = platform.equals("spigot")
                ? RuntimePlatform.SPIGOT : RuntimePlatform.CRAFTBUKKIT;
        String serverName = platform.equals("spigot") ? "Spigot" : "CraftBukkit";
        boolean activeExpectation = expect.equals("active");
        // The active lane mirrors the real cells' modern official form; the disabled lane
        // exercises the legacy grammar at an unqualified coordinate.
        String implementation = activeExpectation
                ? "4678-" + (expectedFamily == RuntimePlatform.SPIGOT ? "Spigot" : "Bukkit")
                        + "-" + SYNTHETIC_BUILD_ID + " (MC: " + minecraft + ")"
                : "git-" + (expectedFamily == RuntimePlatform.SPIGOT ? "Spigot" : "CraftBukkit")
                        + "-" + SYNTHETIC_BUILD_ID + " (MC: " + minecraft + ")";
        String apiRevision = minecraft + "-R0.1-SNAPSHOT";
        ServerIdentity identity = new ServerIdentity(serverName, implementation, apiRevision);
        var parsed = BukkitCoordinateParser.parse(identity, javaFeature);
        require(parsed.coordinate() != null, platform + " official synthetic coordinate parses");
        require(parsed.coordinate().family() == expectedFamily, platform + " family classification");

        var selection = BukkitAdapterSelector.select(parsed.coordinate());
        if (activeExpectation) {
            require(selection.registration() != null, platform + " selects the registered tuple");
        } else {
            require(selection.registration() == null && selection.rejectionReason()
                    .contains("No qualified Bukkit-family adapter"), platform + " selector denial");
        }

        var facade = new BukkitRejectionProbe.ProbeFacade(identity);
        facade.serverClasses = platform.equals("spigot");
        BukkitBootstrap bootstrap = new BukkitBootstrap(facade);
        bootstrap.enable(javaFeature);
        int channelCount = facade.registeredIncoming.size() + facade.registeredOutgoing.size();
        if (activeExpectation) {
            require(!facade.disabled && bootstrap.active(), platform + " activates without disabling");
            require(channelCount == 5, platform + " holds the five Jade channels");
            require(facade.scheduledTasks == 0, platform + " activates without scheduled work");
            require(facade.messages.stream().anyMatch(line -> line.contains(
                    "Experimental JadeBridge adapter active for Minecraft " + minecraft)),
                    platform + " logs the activation marker");
            require(facade.messages.stream().anyMatch(line -> line.contains(
                    "Jade channels registered: ")), platform + " logs channel evidence");
        } else {
            require(facade.disabled && facade.scheduledTasks == 0,
                    platform + " disabled without scheduled work");
            require(bootstrap.rejectionReason().contains("no Jade channels were registered"),
                    platform + " bootstrap rejects before channels");
            require(channelCount == 0, platform + " registers no channels");
        }

        AdapterCoordinate unqualified = new AdapterCoordinate(ArtifactKind.BUKKIT_FAMILY, expectedFamily,
                minecraft, apiRevision, "synthetic-harness-b2", "synthetic-harness-jade", javaFeature);
        var descriptor = BukkitDescriptorLoader.failClosed(BukkitHarnessDryRunProbe.class.getClassLoader())
                .load(unqualified, parsed.coordinate());
        require(descriptor.descriptorSet() == null && descriptor.rejectionReason()
                .contains("Unknown descriptor mapping era"), platform + " unqualified era denial");
        require(BukkitAdapterSelector.registeredAdapterCount() == 2,
                "qualified adapter map holds exactly the two B3 tuples");

        System.out.println("BUKKIT_DRY_RUN_RESULT platform=" + platform
                + " expectation=" + expect + " actual=" + expect + " adapters=2 scheduledTasks=0 java="
                + Runtime.version().feature() + " channels=" + channelCount + " descriptor=denied");
        if (activeExpectation) {
            System.out.println("PASS harness SERVER_PLATFORM=" + platform
                    + " SERVER_BOOTSTRAP_KIND=direct-jar EXPECT_ADAPTER=active -> lifecycle-only"
                    + " activation, five Jade channels, no client claim");
        } else {
            System.out.println("PASS harness SERVER_PLATFORM=" + platform
                    + " SERVER_BOOTSTRAP_KIND=direct-jar EXPECT_ADAPTER=disabled -> "
                    + bootstrap.rejectionReason());
        }
    }

    private static void require(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError("Harness dry-run failed: " + label);
        }
    }
}
