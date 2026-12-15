package com.darkspirit69.jadebridge.bukkit;

import com.darkspirit69.jadebridge.compat.ArtifactKind;
import com.darkspirit69.jadebridge.compat.RuntimePlatform;
import java.util.List;

/** Shell-driven, JDK-25-hosted dry-run of Bukkit coordinate selection without a server or JavaPlugin loader. */
public final class BukkitHarnessDryRunProbe {
    private static final String SYNTHETIC_BUILD_ID = "0123456789abcdef0123456789abcdef01234567";

    private BukkitHarnessDryRunProbe() {
    }

    public static void main(String[] args) {
        String requested = System.getProperty("jadebridge.probe.platform", "all");
        String minecraft = System.getProperty("jadebridge.probe.minecraft", "26.4");
        int expectedJava = Integer.parseInt(System.getProperty("jadebridge.probe.java", "25"));
        require(Runtime.version().feature() == expectedJava,
                "probe host Java must equal EXPECTED_JAVA=" + expectedJava);
        List<String> platforms = switch (requested) {
            case "all" -> List.of("spigot", "craftbukkit");
            case "spigot", "craftbukkit" -> List.of(requested);
            default -> throw new AssertionError("Unsupported dry-run SERVER_PLATFORM: " + requested);
        };
        System.out.println("JVM-only Bukkit harness dry-run: synthetic official identity; no server/EULA/world/client");
        for (String platform : platforms) {
            run(platform, minecraft, expectedJava);
        }
        System.out.flush();
    }

    private static void run(String platform, String minecraft, int javaFeature) {
        RuntimePlatform expectedFamily = platform.equals("spigot")
                ? RuntimePlatform.SPIGOT : RuntimePlatform.CRAFTBUKKIT;
        String implementation = "git-" + (expectedFamily == RuntimePlatform.SPIGOT ? "Spigot" : "CraftBukkit")
                + "-" + SYNTHETIC_BUILD_ID + " (MC: " + minecraft + ")";
        String apiRevision = minecraft + "-R0.1-SNAPSHOT";
        ServerIdentity identity = new ServerIdentity("CraftBukkit", implementation, apiRevision);
        var parsed = BukkitCoordinateParser.parse(identity, javaFeature);
        require(parsed.coordinate() != null, platform + " official synthetic coordinate parses");
        require(parsed.coordinate().family() == expectedFamily, platform + " family classification");

        var selection = BukkitAdapterSelector.select(parsed.coordinate());
        require(selection.registration() == null && selection.rejectionReason()
                .contains("No qualified Bukkit-family adapter"), platform + " selector denial");

        var facade = new BukkitRejectionProbe.ProbeFacade(identity);
        BukkitBootstrap bootstrap = new BukkitBootstrap(facade);
        bootstrap.enable(javaFeature);
        require(facade.disabled && facade.scheduledTasks == 0, platform + " disabled without scheduled work");
        require(bootstrap.rejectionReason().contains("no Jade channels were registered"),
                platform + " bootstrap rejects before channels");

        AdapterCoordinate unqualified = new AdapterCoordinate(ArtifactKind.BUKKIT_FAMILY, expectedFamily,
                minecraft, apiRevision, "synthetic-harness-b2", "synthetic-harness-jade", javaFeature);
        var descriptor = BukkitDescriptorLoader.failClosed(BukkitHarnessDryRunProbe.class.getClassLoader())
                .load(unqualified, parsed.coordinate());
        require(descriptor.descriptorSet() == null && descriptor.rejectionReason()
                .contains("Unknown descriptor mapping era"), platform + " unqualified era denial");
        require(BukkitAdapterSelector.registeredAdapterCount() == 0, "qualified adapter map remains empty");

        System.out.println("BUKKIT_DRY_RUN_RESULT platform=" + platform
                + " expectation=disabled actual=disabled adapters=0 scheduledTasks=0 java="
                + Runtime.version().feature() + " descriptor=denied");
        System.out.println("PASS harness SERVER_PLATFORM=" + platform
                + " SERVER_BOOTSTRAP_KIND=direct-jar EXPECT_ADAPTER=disabled -> "
                + bootstrap.rejectionReason());
    }

    private static void require(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError("Harness dry-run failed: " + label);
        }
    }
}
