package com.darkspirit69.jadebridge.util;

import java.lang.reflect.Field;
import org.jspecify.annotations.Nullable;

/** Shared fail-soft reflection helpers for version-specific loot internals. */
public final class ReflectiveFields {
    private ReflectiveFields() {
    }

    @Nullable
    @SuppressWarnings("unchecked")
    public static <T> T value(@Nullable Field field, Object owner) {
        if (field == null) {
            return null;
        }
        try {
            return (T) field.get(owner);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    @Nullable
    public static Field field(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
