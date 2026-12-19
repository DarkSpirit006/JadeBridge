package com.darkspirit69.jadebridge.provider;

import java.util.function.BooleanSupplier;

/** Shared fail-closed permission decision for Jade debug providers. */
public final class ProviderPermissionPolicy {
    private ProviderPermissionPolicy() {
    }

    /**
     * Evaluate the platform's gamemaster permission lazily, and reject a missing check.
     * Keeping the decision here makes positive and negative permission paths testable
     * without constructing a live server player.
     */
    public static boolean hasGamemasterPermission(BooleanSupplier permissionCheck) {
        return permissionCheck != null && permissionCheck.getAsBoolean();
    }
}
