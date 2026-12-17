package com.darkspirit69.jadebridge.bukkit;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    private static final String MODERN_SPIGOT_VERSION = "4678-Spigot-5a3158f-c0953e4 (MC: 26.4)";
    private static final String MODERN_CRAFTBUKKIT_VERSION = "4678-Bukkit-c0953e4 (MC: 26.4)";

    @Test
    void everyUnqualifiedIdentityDisablesItselfBeforeAnyChannelOrAdapterInitialization() {
        List<ServerIdentity> identities = List.of(
                new ServerIdentity("Unknown", "custom-build", "unknown"),
                new ServerIdentity("Purpur", "Purpur (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"),
                new ServerIdentity("Paper", "Paper (MC: 1.21.11)", "1.21.11-R0.2-SNAPSHOT"),
                new ServerIdentity("CraftBukkit", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                        "1.21.11-R0.2-SNAPSHOT"),
                new ServerIdentity("CraftBukkit", "git-CraftBukkit-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                        "1.21.11-R0.2-SNAPSHOT"),
                new ServerIdentity("Spigot", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 1.21.11)",
                        "1.21.11-R0.2-SNAPSHOT"));
        for (ServerIdentity identity : identities) {
            FakeFacade facade = new FakeFacade(identity);
            facade.serverClasses = identity.serverName().equals("Spigot");
            BukkitBootstrap bootstrap = new BukkitBootstrap(facade);
            bootstrap.enable(21);
            assertTrue(facade.disabled, identity.toString());
            assertTrue(facade.errors.get(0).contains(bootstrap.rejectionReason()));
            assertEquals(0, facade.syncTasks);
            assertEquals(0, facade.asyncTasks);
            assertTrue(facade.registeredIncoming.isEmpty(), identity.toString());
            assertTrue(facade.registeredOutgoing.isEmpty(), identity.toString());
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

            CommandSender sender = newCommandSender();
            assertTrue(bootstrap.onCommand(sender, new String[] {"status"}));
            assertTrue(facade.plainMessages.get(0).contains(marker));
            assertTrue(bootstrap.onCommand(sender, new String[0]));
            assertEquals(List.of("status"), bootstrap.tabComplete(sender, new String[] {"st"}));
            assertEquals(List.of(), bootstrap.tabComplete(sender, new String[] {"status", "extra"}));
            assertNull(ArtifactConflictGuardProbe.bukkitEntryWithoutConflict());
        }
    }

    @Test
    void bothFlavorsActivateWhenTheFamilyCrossCheckAgrees() {
        FakeFacade spigotFacade = new FakeFacade(new ServerIdentity(
                "Spigot", MODERN_SPIGOT_VERSION, "26.4-R0.1-SNAPSHOT"));
        spigotFacade.serverClasses = true;
        BukkitBootstrap spigotBootstrap = new BukkitBootstrap(spigotFacade);
        spigotBootstrap.enable(25);
        assertFalse(spigotFacade.disabled, "Spigot 26.4 must activate");
        assertTrue(spigotBootstrap.active());
        assertEquals("26.4 on SPIGOT", spigotBootstrap.activeCoordinate());
        assertEquals(List.of("jade:client_handshake", "jade:request_block", "jade:request_entity"),
                spigotFacade.registeredIncoming);
        assertEquals(List.of("jade:server_handshake", "jade:receive_data"),
                spigotFacade.registeredOutgoing);
        assertTrue(spigotFacade.messages.stream().anyMatch(line -> line.contains(
                "Experimental JadeBridge adapter active for Minecraft 26.4 on SPIGOT")));
        assertTrue(spigotFacade.messages.stream().anyMatch(line -> line.contains(
                "Spigot 26.4 Jade adapter registered: lifecycle evidence only; no Jade-client verification")));
        assertTrue(spigotFacade.messages.stream().anyMatch(line -> line.contains(
                "Jade channels registered: jade:client_handshake")));

        FakeFacade craftBukkitFacade = new FakeFacade(new ServerIdentity(
                "CraftBukkit", MODERN_CRAFTBUKKIT_VERSION, "26.4-R0.1-SNAPSHOT"));
        craftBukkitFacade.serverClasses = false;
        BukkitBootstrap craftBukkitBootstrap = new BukkitBootstrap(craftBukkitFacade);
        craftBukkitBootstrap.enable(25);
        assertFalse(craftBukkitFacade.disabled, "CraftBukkit 26.4 must activate");
        assertTrue(craftBukkitBootstrap.active());
        assertEquals("26.4 on CRAFTBUKKIT", craftBukkitBootstrap.activeCoordinate());
        assertEquals(3, craftBukkitFacade.registeredIncoming.size());
        assertEquals(2, craftBukkitFacade.registeredOutgoing.size());
        assertTrue(craftBukkitFacade.messages.stream().anyMatch(line -> line.contains(
                "CraftBukkit 26.4 Jade adapter registered:")));

        // Active-state commands stay diagnostic and make no provider or client claim.
        CommandSender sender = newCommandSender();
        assertTrue(spigotBootstrap.onCommand(sender, new String[] {"status"}));
        assertTrue(spigotFacade.plainMessages.get(0).contains("(active, lifecycle-only)"));
        assertTrue(spigotBootstrap.onCommand(sender, new String[] {"providers"}));
        assertTrue(spigotFacade.plainMessages.get(1).contains("no Jade providers are registered"));
        assertTrue(spigotBootstrap.tabComplete(sender, new String[] {"st"}).contains("status"));

        // Shutdown releases the channels exactly once.
        spigotBootstrap.deactivate();
        assertFalse(spigotBootstrap.active());
        assertTrue(spigotFacade.unregistered);
        assertTrue(spigotFacade.messages.stream().anyMatch(line ->
                line.contains("Experimental JadeBridge adapter shutdown completed.")));
        spigotBootstrap.deactivate();
    }

    @Test
    void familyCrossCheckMismatchFailsClosedBeforeSelection() {
        FakeFacade spigotWithoutMarker = new FakeFacade(new ServerIdentity(
                "Spigot", MODERN_SPIGOT_VERSION, "26.4-R0.1-SNAPSHOT"));
        spigotWithoutMarker.serverClasses = false;
        BukkitBootstrap deniedSpigot = new BukkitBootstrap(spigotWithoutMarker);
        deniedSpigot.enable(25);
        assertTrue(spigotWithoutMarker.disabled);
        assertFalse(deniedSpigot.active());
        assertTrue(deniedSpigot.rejectionReason().contains(
                "Family cross-check failed for Spigot identity"));
        assertTrue(spigotWithoutMarker.registeredIncoming.isEmpty());
        assertTrue(spigotWithoutMarker.registeredOutgoing.isEmpty());

        FakeFacade craftBukkitWithMarker = new FakeFacade(new ServerIdentity(
                "CraftBukkit", MODERN_CRAFTBUKKIT_VERSION, "26.4-R0.1-SNAPSHOT"));
        craftBukkitWithMarker.serverClasses = true;
        BukkitBootstrap deniedCraftBukkit = new BukkitBootstrap(craftBukkitWithMarker);
        deniedCraftBukkit.enable(25);
        assertTrue(craftBukkitWithMarker.disabled);
        assertFalse(deniedCraftBukkit.active());
        assertTrue(deniedCraftBukkit.rejectionReason().contains(
                "Family cross-check failed for CraftBukkit identity"));
        assertTrue(craftBukkitWithMarker.registeredIncoming.isEmpty());
        assertTrue(craftBukkitWithMarker.registeredOutgoing.isEmpty());
    }

    @Test
    void unknownAndDerivativeNamesAreNeverAbsorbedEvenWithSpigotClassesPresent() {
        String[][] identities = {
            {"Paper", "Paper (MC: 26.4)", "Ineligible PAPER"},
            {"Purpur", "Purpur (MC: 26.4)", "Ineligible PURPUR"},
            {"Folia", "Folia (MC: 26.4)", "Ineligible FOLIA"},
            {"UnknownServer", "custom build", "Unknown or custom server identity"}
        };
        for (String[] identity : identities) {
            FakeFacade facade = new FakeFacade(
                    new ServerIdentity(identity[0], identity[1], "26.4-R0.1-SNAPSHOT"));
            facade.serverClasses = true;
            BukkitBootstrap bootstrap = new BukkitBootstrap(facade);
            bootstrap.enable(25);
            assertTrue(facade.disabled, identity[0]);
            assertTrue(bootstrap.rejectionReason().contains(identity[2]), identity[0]);
            assertFalse(bootstrap.active());
            assertTrue(facade.registeredIncoming.isEmpty(), identity[0]);
            assertTrue(facade.registeredOutgoing.isEmpty(), identity[0]);
        }
    }

    @Test
    void absenceOfATupleStillDeniesEvenWhenTheFamilyCrossCheckPasses() {
        FakeFacade facade = new FakeFacade(new ServerIdentity(
                "Spigot", "git-Spigot-" + SYNTHETIC_BUILD_ID + " (MC: 26.3)", "26.3-R0.1-SNAPSHOT"));
        facade.serverClasses = true;
        BukkitBootstrap bootstrap = new BukkitBootstrap(facade);
        bootstrap.enable(25);
        assertTrue(facade.disabled);
        assertFalse(bootstrap.active());
        assertTrue(bootstrap.rejectionReason().contains("No qualified Bukkit-family adapter"));
        assertTrue(facade.registeredIncoming.isEmpty());
        assertTrue(facade.registeredOutgoing.isEmpty());
        assertEquals(2, BukkitAdapterSelector.registeredAdapterCount());
    }

    private static CommandSender newCommandSender() {
        return (CommandSender) java.lang.reflect.Proxy.newProxyInstance(
                CommandSender.class.getClassLoader(), new Class<?>[] {CommandSender.class},
                (proxy, method, args) -> null);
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
        private boolean serverClasses;
        private boolean unregistered;
        private int syncTasks;
        private int asyncTasks;
        private final List<String> errors = new ArrayList<>();
        private final List<String> messages = new ArrayList<>();
        private final List<String> plainMessages = new ArrayList<>();
        private final List<String> registeredIncoming = new ArrayList<>();
        private final List<String> registeredOutgoing = new ArrayList<>();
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
                messages.add(record.getMessage());
                if (record.getLevel().intValue() >= java.util.logging.Level.SEVERE.intValue()) {
                    errors.add(record.getMessage());
                }
                return false;
            });
            return logger;
        }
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
            unregistered = true;
        }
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
