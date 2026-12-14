package com.darkspirit69.jadebridge.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class RuntimePlatformTest {

    @Test
    void identifiesPaperFamilyBeforeTargetAdapterSelection() {
        assertEquals(RuntimePlatform.PAPER,
                RuntimePlatform.detect("Paper", "Paper version 26.4-58"));
        assertEquals(RuntimePlatform.PURPUR,
                RuntimePlatform.detect("Purpur", "Purpur (MC: 26.4)"));
        assertEquals(RuntimePlatform.FOLIA,
                RuntimePlatform.detect("Folia", "Folia version 26.4-58"));
    }

    @Test
    void identifiesSpigotFamilyButDoesNotClaimSupport() {
        assertEquals(RuntimePlatform.SPIGOT,
                RuntimePlatform.detect("CraftBukkit", "git-Spigot-abc (MC: 1.21.1)"));
        assertEquals(RuntimePlatform.CRAFTBUKKIT,
                RuntimePlatform.detect("CraftBukkit", "CraftBukkit version 1.21.1"));
        assertFalse(RuntimePlatform.SPIGOT.isSupportedByCurrentPlugin());
        assertFalse(RuntimePlatform.CRAFTBUKKIT.isSupportedByCurrentPlugin());
    }

    @Test
    void onlyExactPaperIdentityIsAllowedByCurrentDescriptor() {
        assertTrue(RuntimePlatform.PAPER.isSupportedByCurrentPlugin());
        assertFalse(RuntimePlatform.PURPUR.isSupportedByCurrentPlugin());
        assertFalse(RuntimePlatform.FOLIA.isSupportedByCurrentPlugin());
        assertFalse(RuntimePlatform.UNKNOWN.isSupportedByCurrentPlugin());
    }

    @Test
    void handlesMissingMetadataWithoutThrowing() {
        assertEquals(RuntimePlatform.UNKNOWN, RuntimePlatform.detect(null, null));
        assertEquals(RuntimePlatform.UNKNOWN, RuntimePlatform.detect("ExampleServer", "unknown build"));
        assertEquals(RuntimePlatform.UNKNOWN, RuntimePlatform.detect("Paper fork", "Paper-based implementation"));
    }

    @Test
    void requiresAnExactMinecraftVersionMatch() {
        assertTrue(RuntimePlatform.matchesMinecraftVersion("26.4", "26.4"));
        assertFalse(RuntimePlatform.matchesMinecraftVersion("26.4", "1.21.1"));
        assertFalse(RuntimePlatform.matchesMinecraftVersion("1.21.1", "1.21.10"));
        assertFalse(RuntimePlatform.matchesMinecraftVersion(null, "26.4"));
    }

    @Test
    void preflightClassHasJava21ClassFileVersion() throws IOException {
        byte[] bytes = readClassBytes();
        int majorVersion = ((bytes[6] & 0xff) << 8) | (bytes[7] & 0xff);
        assertEquals(65, majorVersion);
    }

    @Test
    void preflightClassConstantPoolHasNoServerApiOrNmsLinks() throws IOException {
        String constantPoolText = new String(readClassBytes(), StandardCharsets.ISO_8859_1);
        assertFalse(constantPoolText.contains("org/bukkit/"));
        assertFalse(constantPoolText.contains("io/papermc/paper/"));
        assertFalse(constantPoolText.contains("net/minecraft/"));
    }

    private static byte[] readClassBytes() throws IOException {
        try (InputStream input = RuntimePlatform.class.getResourceAsStream("RuntimePlatform.class")) {
            if (input == null) {
                throw new IOException("RuntimePlatform.class resource is missing");
            }
            return input.readAllBytes();
        }
    }
}
