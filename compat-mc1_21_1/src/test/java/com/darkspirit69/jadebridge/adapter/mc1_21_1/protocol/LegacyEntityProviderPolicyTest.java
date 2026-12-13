package com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LegacyEntityProviderPolicyTest {
    @Test
    void jadeEntityProvidersArePublicLikeThePinnedUpstreamProviders() {
        assertTrue(LegacyEntityProviderPolicy.MOB_GROWTH.isAllowed(permission -> false));
        assertTrue(LegacyEntityProviderPolicy.MOB_GROWTH.isAllowed(permission -> true));
        assertTrue(LegacyEntityProviderPolicy.STATUS_EFFECTS.isAllowed(permission -> false));
        assertTrue(LegacyEntityProviderPolicy.STATUS_EFFECTS.isAllowed(permission -> true));
    }

    @Test
    void futurePermissionGatedEntityProviderRequiresItsDeclaredPermission() {
        var protectedProvider = new LegacyEntityProviderPolicy.Provider(
                1, "jadebridge:test_sensitive", "jadebridge.entity.sensitive");
        assertFalse(protectedProvider.isAllowed(permission -> false));
        assertTrue(protectedProvider.isAllowed("jadebridge.entity.sensitive"::equals));
    }

    @Test
    void onlyAdvertisedProviderIndexHasPermissionMetadata() {
        assertTrue(LegacyEntityProviderPolicy.byWireIndex(
                Jade15EntityRequestCodec.MOB_GROWTH_PROVIDER_INDEX).isPresent());
        assertTrue(LegacyEntityProviderPolicy.byWireIndex(
                Jade15EntityRequestCodec.STATUS_EFFECTS_PROVIDER_INDEX).isPresent());
        assertTrue(LegacyEntityProviderPolicy.byWireIndex(2).isEmpty());
    }

    @Test
    void computesBabyGrowthDurationUsingTheJade15111AgeConvention() {
        assertEquals(24_000, LegacyEntityProviderPolicy.mobGrowthTicksFromAge(-24_000));
        assertNull(LegacyEntityProviderPolicy.mobGrowthTicksFromAge(0));
        assertNull(LegacyEntityProviderPolicy.mobGrowthTicksFromAge(24_000));
        assertNull(LegacyEntityProviderPolicy.mobGrowthTicksFromAge(Integer.MIN_VALUE));
        assertEquals(1200, LegacyEntityProviderPolicy.mobGrowthTicksFromTadpole(1200));
        assertNull(LegacyEntityProviderPolicy.mobGrowthTicksFromTadpole(0));
    }
}
