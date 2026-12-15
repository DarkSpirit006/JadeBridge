package com.darkspirit69.jadebridge.bukkit.era26_4;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class EraProviderTestSupport {
    private EraProviderTestSupport() {
    }

    static <T> T mock(Class<T> primaryType, Map<String, Object> values, Class<?>... additionalTypes) {
        Set<Class<?>> types = new LinkedHashSet<>();
        types.add(primaryType);
        for (Class<?> type : additionalTypes) {
            types.add(type);
        }
        RecordingHandler handler = new RecordingHandler(values);
        Object proxy = Proxy.newProxyInstance(primaryType.getClassLoader(),
                types.toArray(Class<?>[]::new), handler);
        return primaryType.cast(proxy);
    }

    static RecordingHandler handler(Object proxy) {
        return (RecordingHandler) Proxy.getInvocationHandler(proxy);
    }

    static void assertHex(String expectedHex, Optional<byte[]> actual) {
        byte[] expected = java.util.HexFormat.of().parseHex(expectedHex.replace(" ", ""));
        assertArrayEquals(expected, actual.orElseThrow(() -> new AssertionError("Expected provider bytes")));
    }

    static final class RecordingHandler implements InvocationHandler {
        private static final Map<Class<?>, Object> PRIMITIVE_DEFAULTS = Map.of(
                boolean.class, false, byte.class, (byte) 0, short.class, (short) 0,
                char.class, (char) 0, int.class, 0, long.class, 0L,
                float.class, 0.0F, double.class, 0.0D);

        private final Map<String, Object> values;
        private final Map<String, Integer> calls = new HashMap<>();

        private RecordingHandler(Map<String, Object> values) {
            this.values = Map.copyOf(values);
        }

        int calls(String methodName) {
            return calls.getOrDefault(methodName, 0);
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            String name = method.getName();
            if (method.getDeclaringClass() == Object.class) {
                return switch (name) {
                    case "toString" -> "SyntheticBukkitProxy@" + Integer.toHexString(System.identityHashCode(proxy));
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new AssertionError(name);
                };
            }
            calls.merge(name, 1, Integer::sum);
            if (values.containsKey(name)) {
                Object value = values.get(name);
                if (value instanceof ThrowingSupplier<?> supplier) {
                    return supplier.get();
                }
                return value;
            }
            return defaultValue(method.getReturnType());
        }

        private static Object defaultValue(Class<?> type) {
            if (!type.isPrimitive()) {
                return type == Optional.class ? Optional.empty() : null;
            }
            return type == void.class ? null : PRIMITIVE_DEFAULTS.get(type);
        }
    }

    @FunctionalInterface
    interface ThrowingSupplier<T> {
        T get();
    }
}
