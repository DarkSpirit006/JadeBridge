package com.darkspirit69.jadebridge.provider;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable neutral provider order for one Jade contract. Distinct provider
 * instances receive sequential wire IDs in first-registration manifest order.
 */
public final class ProviderManifest {
    private final String jadeContract;
    private final List<Entry> entries;

    private ProviderManifest(String jadeContract, List<Entry> entries) {
        this.jadeContract = jadeContract;
        this.entries = List.copyOf(entries);
    }

    public static Builder builder(String jadeContract) {
        return new Builder(jadeContract);
    }

    public String jadeContract() {
        return jadeContract;
    }

    public List<Entry> entries() {
        return entries;
    }

    public List<ResourceId> uids() {
        return entries.stream().map(Entry::uid).toList();
    }

    public Optional<Entry> entry(int wireId) {
        return wireId >= 0 && wireId < entries.size() ? Optional.of(entries.get(wireId)) : Optional.empty();
    }

    public int size() {
        return entries.size();
    }

    public record Entry(
            ResourceId uid, int wireId, int registrationOrdinal, int priority, String wireEra) {
        public Entry {
            Objects.requireNonNull(uid, "uid");
            if (wireId < 0 || registrationOrdinal < 0) {
                throw new IllegalArgumentException("Provider ordinals must be non-negative");
            }
            if (wireEra == null || wireEra.isBlank()) {
                throw new IllegalArgumentException("Provider wire era must be explicit");
            }
        }
    }

    public static final class Builder {
        private final String jadeContract;
        private final List<Entry> entries = new ArrayList<>();
        private final Map<Object, ResourceId> seenInstances = new IdentityHashMap<>();
        private int nextRegistrationOrdinal;

        private Builder(String jadeContract) {
            if (jadeContract == null || jadeContract.isBlank()) {
                throw new IllegalArgumentException("Jade contract must be explicit");
            }
            this.jadeContract = jadeContract;
        }

        /** Repeated target bindings of one instance do not allocate another wire ID. */
        public Builder register(Object providerInstance, ResourceId uid, int priority, String wireEra) {
            Objects.requireNonNull(providerInstance, "providerInstance");
            Objects.requireNonNull(uid, "uid");
            int ordinal = nextRegistrationOrdinal++;
            ResourceId previous = seenInstances.putIfAbsent(providerInstance, uid);
            if (previous != null) {
                if (!previous.equals(uid)) {
                    throw new IllegalArgumentException("One provider instance cannot change its UID");
                }
                return this;
            }
            entries.add(new Entry(uid, entries.size(), ordinal, priority, wireEra));
            return this;
        }

        public ProviderManifest build() {
            return new ProviderManifest(jadeContract, entries);
        }
    }
}
