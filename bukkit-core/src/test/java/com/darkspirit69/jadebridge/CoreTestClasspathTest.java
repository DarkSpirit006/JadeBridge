package com.darkspirit69.jadebridge;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Runtime proof in addition to Gradle's resolved test-classpath scan. */
class CoreTestClasspathTest {
    @Test
    void onlyBukkitApiIsVisibleNeverServerPaperNmsOrForbiddenLibraries() {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        assertNotNull(loader.getResource("org/bukkit/Server.class"), "oldest common Bukkit API must be present");
        String[] absentClasses = {
            "org.bukkit.craftbukkit.CraftServer",
            "org.spigotmc.SpigotConfig",
            "io.papermc.paper.plugin.bootstrap.PluginBootstrap",
            "net.minecraft.server.MinecraftServer",
            "io.netty.buffer.ByteBuf",
            "net.kyori.adventure.text.Component",
            "org.slf4j.LoggerFactory"
        };
        for (String className : absentClasses) {
            assertThrows(ClassNotFoundException.class, () -> Class.forName(className, false, loader), className);
            assertNull(loader.getResource(className.replace('.', '/') + ".class"), className);
        }
    }
}
