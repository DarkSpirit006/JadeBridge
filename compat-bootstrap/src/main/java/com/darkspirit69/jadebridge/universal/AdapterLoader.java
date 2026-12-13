package com.darkspirit69.jadebridge.universal;

import java.util.Optional;

/** Loads an adapter only for a previously accepted selection. */
public final class AdapterLoader {
    private AdapterLoader() {
    }

    public static Optional<JadeAdapter> load(Optional<AdapterSelection> selection, ClassLoader classLoader)
            throws ReflectiveOperationException {
        if (selection.isEmpty()) {
            return Optional.empty();
        }
        String implementation = selection.get().implementationClass();
        Class<?> adapterClass = Class.forName(implementation, true, classLoader);
        Object instance = adapterClass.getDeclaredConstructor().newInstance();
        if (!(instance instanceof JadeAdapter adapter)) {
            throw new IllegalStateException(implementation + " does not implement JadeAdapter");
        }
        return Optional.of(adapter);
    }
}
