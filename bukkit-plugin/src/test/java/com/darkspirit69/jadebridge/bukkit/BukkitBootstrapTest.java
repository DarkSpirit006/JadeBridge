package com.darkspirit69.jadebridge.bukkit;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;

class BukkitBootstrapTest {
    private static final String SYNTHETIC_BUILD_ID = "0123456789abcdef0123456789abcdef01234567";

    @Test
    void everyIdentityDisablesItselfBeforeAnyChannelOrAdapterInitialization() {
        List<ServerIdentity> identities = List.of(
                new ServerIdentity("Unknown", "custom-build", "unknown"),
                new ServerIdentity("Purpur", "Purpur (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"),
                new ServerIdentity("Paper", "Paper (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"),
                new ServerIdentity("CraftBukkit", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                        "1.21.11-R0.2-SNAPSHOT"),
                new ServerIdentity("CraftBukkit", "git-CraftBukkit-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                        "1.21.11-R0.2-SNAPSHOT"));
        for (ServerIdentity identity : identities) {
            FakeFacade facade = new FakeFacade(identity);
            BukkitBootstrap bootstrap = new BukkitBootstrap(facade);
            bootstrap.enable(21);
            assertTrue(facade.disabled, identity.toString());
            assertTrue(facade.errors.get(0).contains(bootstrap.rejectionReason()));
            assertEquals(0, facade.syncTasks);
            assertEquals(0, facade.asyncTasks);
        }
    }

    @Test
    void fixedAndExperimentalPaperMarkersBothRejectAndCommandsRemainDiagnosticOnly() {
        for (String marker : List.of("JadeBridge", "JadeBridgeExperimental")) {
            FakeFacade facade = new FakeFacade(new ServerIdentity("Unknown", "unknown", "unknown"));
            facade.installed = Set.of(marker);
            BukkitBootstrap bootstrap = new BukkitBootstrap(facade);
            bootstrap.enable(21);
            assertTrue(bootstrap.rejectionReason().contains(marker));
            assertTrue(facade.disabled);

            CommandSender sender = (CommandSender) java.lang.reflect.Proxy.newProxyInstance(
                    CommandSender.class.getClassLoader(), new Class<?>[] {CommandSender.class},
                    (proxy, method, args) -> null);
            assertTrue(bootstrap.onCommand(sender, new String[] {"status"}));
            assertTrue(facade.plainMessages.get(0).contains(marker));
            assertTrue(bootstrap.onCommand(sender, new String[0]));
            assertEquals(List.of("status"), bootstrap.tabComplete(sender, new String[] {"st"}));
            assertEquals(List.of(), bootstrap.tabComplete(sender, new String[] {"status", "extra"}));
            assertNull(ArtifactConflictGuardProbe.bukkitEntryWithoutConflict());
        }
    }

    private static final class ArtifactConflictGuardProbe {
        private static String bukkitEntryWithoutConflict() {
            return com.darkspirit69.jadebridge.compat.ArtifactConflictGuard.bukkitEntryRejection(
                    name -> false);
        }
    }

    private static final class FakeFacade implements PlatformFacade {
        private final ServerIdentity identity;
        private Set<String> installed = Set.of();
        private boolean disabled;
        private int syncTasks;
        private int asyncTasks;
        private final List<String> errors = new ArrayList<>();
        private final List<String> plainMessages = new ArrayList<>();
        private final Logger logger = Logger.getAnonymousLogger();

        private FakeFacade(ServerIdentity identity) {
            this.identity = identity;
        }

        @Override public String serverName() { return identity.serverName(); }
        @Override public String serverVersion() { return identity.serverVersion(); }
        @Override public String bukkitVersion() { return identity.bukkitVersion(); }
        @Override public String pluginVersion() { return "test"; }
        @Override public Logger logger() {
            logger.setFilter(record -> {
                errors.add(record.getMessage());
                return false;
            });
            return logger;
        }
        @Override public boolean isPluginInstalled(String name) { return installed.contains(name); }
        @Override public void disableSelf() { disabled = true; }
        @Override public boolean isPrimaryThread() { return true; }
        @Override public void runSync(Runnable task) {
            syncTasks++;
            task.run();
        }
        @Override public void runAsync(Runnable task) {
            asyncTasks++;
            task.run();
        }
        @Override public boolean hasPermission(CommandSender sender, String permission) { return true; }
        @Override public void sendPlain(CommandSender sender, String message) { plainMessages.add(message); }
    }
}
