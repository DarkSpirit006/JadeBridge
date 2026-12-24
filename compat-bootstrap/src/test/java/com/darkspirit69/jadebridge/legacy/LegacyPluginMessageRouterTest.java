package com.darkspirit69.jadebridge.legacy;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;

/**
 * Off-server contract tests for the region-safe plugin-message router: dispatch always
 * goes through the caller-supplied executor (never the Bukkit scheduler), the payload is
 * copied at the boundary, and guarded inputs never schedule work.
 */
class LegacyPluginMessageRouterTest {
    private static final String BLOCK = "jade:request_block";
    private static final String ENTITY = "jade:request_entity";

    @Test
    void routesBlockChannelThroughTheProvidedExecutorWithACopiedPayload() throws Exception {
        byte[] incoming = new byte[] {1, 2, 3, 4};
        List<Runnable> scheduled = new ArrayList<>();
        List<byte[]> handled = new ArrayList<>();

        LegacyPluginMessageRouter.route(testPlugin(), BLOCK, BLOCK, ENTITY, incoming,
                scheduled::add,
                (plugin, payload) -> handled.add(payload),
                (plugin, payload) -> handled.add(payload));

        assertEquals(1, scheduled.size(), "work must be dispatched exactly once via the executor");
        assertTrue(handled.isEmpty(), "handler runs only when the executor runs the work");
        // Mutating the caller's array after routing must not affect the queued payload.
        incoming[0] = 99;
        scheduled.get(0).run();
        assertEquals(1, handled.size());
        assertArrayEquals(new byte[] {1, 2, 3, 4}, handled.get(0));
    }

    @Test
    void routesEntityChannelToTheEntityHandlerOnly() throws Exception {
        byte[] incoming = new byte[] {7, 7};
        List<Runnable> scheduled = new ArrayList<>();
        AtomicReference<String> handler = new AtomicReference<>();

        LegacyPluginMessageRouter.route(testPlugin(), ENTITY, BLOCK, ENTITY, incoming,
                scheduled::add,
                (plugin, payload) -> handler.set("block"),
                (plugin, payload) -> handler.set("entity"));
        scheduled.get(0).run();

        assertEquals("entity", handler.get());
    }

    @Test
    void wrongChannelAndNullPluginNeverScheduleWork() throws Exception {
        List<Runnable> scheduled = new ArrayList<>();

        LegacyPluginMessageRouter.route(testPlugin(), "other:channel", BLOCK, ENTITY,
                new byte[] {1}, scheduled::add,
                (plugin, payload) -> scheduled.add(() -> { }),
                (plugin, payload) -> scheduled.add(() -> { }));
        LegacyPluginMessageRouter.route(null, BLOCK, BLOCK, ENTITY, new byte[] {1},
                scheduled::add,
                (plugin, payload) -> scheduled.add(() -> { }),
                (plugin, payload) -> scheduled.add(() -> { }));

        assertTrue(scheduled.isEmpty(), "guarded inputs must not dispatch or run anything");
    }

    @Test
    void handsTheWorkToTheExecutorVerbatimWithoutRunningIt() throws Exception {
        // The router must never consult Bukkit.isPrimaryThread or Bukkit.getScheduler:
        // it hands the work to the executor verbatim, whatever threading policy the
        // adapter supplies (region-owned inline, otherwise player-scheduler on Folia).
        byte[] incoming = new byte[] {5};
        AtomicReference<Runnable> captured = new AtomicReference<>();
        List<String> handled = new ArrayList<>();

        LegacyPluginMessageRouter.route(testPlugin(), BLOCK, BLOCK, ENTITY, incoming,
                captured::set,
                (plugin, payload) -> handled.add("block"),
                (plugin, payload) -> handled.add("entity"));

        assertNotNull(captured.get(), "executor must receive the work");
        assertTrue(handled.isEmpty(), "router must not run the work itself");
        captured.get().run();
        assertEquals(List.of("block"), handled);
    }

    /**
     * The deprecated unit-test constructor is the supported off-server way to build a
     * plugin handle; the only server touch during init is PluginLogger's
     * {@code getServer().getLogger()}, served by a minimal proxy.
     */
    @SuppressWarnings("deprecation")
    private static JavaPlugin testPlugin() throws Exception {
        PluginDescriptionFile description = new PluginDescriptionFile(new StringReader(
                "name: JadeBridgeRouterTest\nversion: 0.0.0\n"
                + "main: com.darkspirit69.jadebridge.legacy.RouterTestPlugin\n"
                + "description: router test fixture\n"));
        org.bukkit.Server server = (org.bukkit.Server) java.lang.reflect.Proxy.newProxyInstance(
                org.bukkit.Server.class.getClassLoader(),
                new Class<?>[] {org.bukkit.Server.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getLogger" -> java.util.logging.Logger.getLogger("JadeBridgeRouterTest");
                    case "getName" -> "JadeBridgeRouterTest";
                    case "toString" -> "JadeBridgeRouterTest-server";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(
                            "unexpected server call in router test: " + method.getName());
                });
        org.bukkit.plugin.java.JavaPluginLoader loader =
                new org.bukkit.plugin.java.JavaPluginLoader(server);
        return new JavaPlugin(loader, description, null, null) { };
    }
}
