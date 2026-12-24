package com.darkspirit69.jadebridge;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Validated, server-independent {@code namespace:path} identifier for settings,
 * provider UIDs, and neutral manifests. Native registry keys remain adapter types.
 */
public record ResourceId(String namespace, String path) implements Comparable<ResourceId> {
    public static final String DEFAULT_NAMESPACE = "minecraft";

    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");

    public ResourceId {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(path, "path");
        if (!NAMESPACE.matcher(namespace).matches()) {
            throw new IllegalArgumentException("Invalid resource namespace: " + namespace);
        }
        if (!PATH.matcher(path).matches()) {
            throw new IllegalArgumentException("Invalid resource path: " + path);
        }
    }

    /** Matches Minecraft's default-namespace parsing, including an omitted or empty namespace. */
    public static ResourceId parse(String value) {
        Objects.requireNonNull(value, "value");
        int separator = value.indexOf(':');
        if (separator < 0) {
            return withDefaultNamespace(value);
        }
        String namespace = separator == 0 ? DEFAULT_NAMESPACE : value.substring(0, separator);
        return of(namespace, value.substring(separator + 1));
    }

    public static ResourceId of(String namespace, String path) {
        return new ResourceId(namespace, path);
    }

    public static ResourceId fromNamespaceAndPath(String namespace, String path) {
        return of(namespace, path);
    }

    public static ResourceId withDefaultNamespace(String path) {
        return of(DEFAULT_NAMESPACE, path);
    }

    @Override
    public String toString() {
        return namespace + ':' + path;
    }

    @Override
    public int compareTo(ResourceId other) {
        int byNamespace = namespace.compareTo(other.namespace);
        return byNamespace != 0 ? byNamespace : path.compareTo(other.path);
    }
}
