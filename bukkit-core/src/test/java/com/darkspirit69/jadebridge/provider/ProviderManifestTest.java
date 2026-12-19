package com.darkspirit69.jadebridge.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProviderManifestTest {
    @Test
    void distinctInstancesReceiveSequentialWireIdsInFirstRegistrationOrder() {
        Object repeated = new Object();
        Object equalButDistinctA = new String("provider");
        Object equalButDistinctB = new String("provider");
        ProviderManifest manifest = ProviderManifest.builder("jade-21.1.6")
                .register(repeated, ResourceId.parse("jade:first"), 0, "21")
                .register(repeated, ResourceId.parse("jade:first"), 0, "21")
                .register(equalButDistinctA, ResourceId.parse("minecraft:second"), 10, "21")
                .register(equalButDistinctB, ResourceId.parse("minecraft:second"), 10, "21")
                .build();

        assertEquals(3, manifest.size());
        assertEquals(List.of(ResourceId.parse("jade:first"), ResourceId.parse("minecraft:second"),
                ResourceId.parse("minecraft:second")), manifest.uids());
        assertEquals(0, manifest.entries().get(0).wireId());
        assertEquals(0, manifest.entries().get(0).registrationOrdinal());
        assertEquals(1, manifest.entries().get(1).wireId());
        assertEquals(2, manifest.entries().get(1).registrationOrdinal());
        assertEquals(2, manifest.entries().get(2).wireId());
        assertEquals(3, manifest.entries().get(2).registrationOrdinal());
        assertTrue(manifest.entry(-1).isEmpty());
        assertTrue(manifest.entry(3).isEmpty());
    }

    @Test
    void oneInstanceCannotChangeUidAndContractMustBeExplicit() {
        Object provider = new Object();
        ProviderManifest.Builder builder = ProviderManifest.builder("contract")
                .register(provider, ResourceId.parse("jade:first"), 0, "era");
        assertThrows(IllegalArgumentException.class,
                () -> builder.register(provider, ResourceId.parse("jade:other"), 0, "era"));
        assertThrows(IllegalArgumentException.class, () -> ProviderManifest.builder(" "));
    }
}
