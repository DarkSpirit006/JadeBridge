package com.darkspirit69.jadebridge.provider;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProviderPermissionPolicyTest {
    @Test
    void debugProvidersFailClosedWithoutGamemasterPermission() {
        assertFalse(ProviderPermissionPolicy.hasGamemasterPermission(null));
        assertFalse(ProviderPermissionPolicy.hasGamemasterPermission(() -> false));
    }

    @Test
    void debugProvidersServeDataWhenGamemasterPermissionIsGranted() {
        assertTrue(ProviderPermissionPolicy.hasGamemasterPermission(() -> true));
    }
}
