package com.darkspirit69.jadebridge.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProviderRuntimeTest {
    @Test
    void quitAndCloseClearOnlyTheOwningRuntime() {
        UUID player = UUID.randomUUID();
        ResourceId effect = ResourceId.parse("minecraft:speed");
        ProviderRuntime first = new ProviderRuntime();
        ProviderRuntime second = new ProviderRuntime();
        first.effectClock().added(player, effect, 100L);
        second.effectClock().added(player, effect, 200L);
        first.profiles().store(player, "Alex");
        second.profiles().store(player, "Alex");

        first.playerQuit(player);
        assertEquals(0L, first.effectClock().addTime(player, effect));
        assertNull(first.profiles().get(player));
        assertEquals(200L, second.effectClock().addTime(player, effect));
        assertEquals("Alex", second.profiles().get(player));

        first.close();
        second.close();
        assertEquals(0, second.effectClock().trackedEntities());
        assertNull(second.profiles().get(player));
    }
}
