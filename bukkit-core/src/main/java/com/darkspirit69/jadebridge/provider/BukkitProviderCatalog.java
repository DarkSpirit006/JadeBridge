package com.darkspirit69.jadebridge.provider;

import com.darkspirit69.jadebridge.ResourceId;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;

/** Immutable block/entity manifests and explicit Bukkit target bindings for one partial Jade contract. */
public final class BukkitProviderCatalog {
    private final ProviderManifest blockManifest;
    private final ProviderManifest entityManifest;
    private final List<Binding<BukkitBlockProvider>> blocks;
    private final List<Binding<BukkitEntityProvider>> entities;

    private BukkitProviderCatalog(Builder builder) {
        blockManifest = builder.blocks.manifest.build();
        entityManifest = builder.entities.manifest.build();
        blocks = builder.blocks.freeze(blockManifest);
        entities = builder.entities.freeze(entityManifest);
    }

    public static Builder builder(String jadeContract, String wireEra) {
        return new Builder(jadeContract, wireEra);
    }

    public ProviderManifest blockManifest() {
        return blockManifest;
    }

    public ProviderManifest entityManifest() {
        return entityManifest;
    }

    public List<Binding<BukkitBlockProvider>> blocks() {
        return blocks;
    }

    public List<Binding<BukkitEntityProvider>> entities() {
        return entities;
    }

    public Binding<BukkitBlockProvider> block(int wireId) {
        return wireId >= 0 && wireId < blocks.size() ? blocks.get(wireId) : null;
    }

    public Binding<BukkitEntityProvider> entity(int wireId) {
        return wireId >= 0 && wireId < entities.size() ? entities.get(wireId) : null;
    }

    public record Binding<P extends BukkitProvider>(
            P provider, ProviderManifest.Entry manifestEntry, List<Class<?>> targetTypes) {
        public Binding {
            Objects.requireNonNull(provider, "provider");
            Objects.requireNonNull(manifestEntry, "manifestEntry");
            targetTypes = List.copyOf(targetTypes);
            if (targetTypes.isEmpty()) {
                throw new IllegalArgumentException("A provider requires at least one target binding");
            }
        }
    }

    public static final class Builder {
        private final LaneBuilder<BukkitBlockProvider> blocks;
        private final LaneBuilder<BukkitEntityProvider> entities;

        private Builder(String jadeContract, String wireEra) {
            blocks = new LaneBuilder<>(jadeContract, wireEra);
            entities = new LaneBuilder<>(jadeContract, wireEra);
        }

        public Builder registerBlock(BukkitBlockProvider provider, Class<?> targetType) {
            Objects.requireNonNull(targetType, "targetType");
            if (!Block.class.isAssignableFrom(targetType) && !BlockState.class.isAssignableFrom(targetType)
                    && !BlockData.class.isAssignableFrom(targetType)) {
                throw new IllegalArgumentException("Not a Bukkit block target type: " + targetType.getName());
            }
            blocks.register(provider, targetType, BukkitProviderCatalog::isBlockTarget);
            return this;
        }

        public Builder registerEntity(BukkitEntityProvider provider, Class<?> targetType) {
            entities.register(provider, targetType,
                    type -> Entity.class.isAssignableFrom(Objects.requireNonNull(type, "targetType")));
            return this;
        }

        public BukkitProviderCatalog build() {
            return new BukkitProviderCatalog(this);
        }
    }

    private static boolean isBlockTarget(Class<?> type) {
        return Block.class.isAssignableFrom(type) || BlockState.class.isAssignableFrom(type)
                || BlockData.class.isAssignableFrom(type);
    }

    private static final class MutableBinding<P> {
        private final P provider;
        private final int index;
        private final List<Class<?>> targetTypes = new ArrayList<>();

        private MutableBinding(P provider, int index) {
            this.provider = provider;
            this.index = index;
        }
    }

    private static final class LaneBuilder<P extends BukkitProvider> {
        private final ProviderManifest.Builder manifest;
        private final String wireEra;
        private final List<MutableBinding<P>> ordered = new ArrayList<>();
        private final Map<P, MutableBinding<P>> byInstance = new IdentityHashMap<>();
        private final Map<ResourceId, P> uidOwners = new LinkedHashMap<>();

        private LaneBuilder(String jadeContract, String wireEra) {
            manifest = ProviderManifest.builder(jadeContract);
            if (wireEra == null || wireEra.isBlank()) {
                throw new IllegalArgumentException("Provider wire era must be explicit");
            }
            this.wireEra = wireEra;
        }

        private void register(P provider, Class<?> targetType, Predicate<Class<?>> targetValidator) {
            Objects.requireNonNull(provider, "provider");
            if (!targetValidator.test(targetType)) {
                throw new IllegalArgumentException("Invalid Bukkit target type: " + targetType.getName());
            }
            P uidOwner = uidOwners.putIfAbsent(provider.uid(), provider);
            if (uidOwner != null && uidOwner != provider) {
                throw new IllegalArgumentException("Duplicate provider UID in one lane: " + provider.uid());
            }
            MutableBinding<P> binding = byInstance.get(provider);
            if (binding == null) {
                binding = new MutableBinding<>(provider, ordered.size());
                byInstance.put(provider, binding);
                ordered.add(binding);
            }
            manifest.register(provider, provider.uid(), provider.priority(), wireEra);
            if (!binding.targetTypes.contains(targetType)) {
                binding.targetTypes.add(targetType);
            }
        }

        private List<Binding<P>> freeze(ProviderManifest frozenManifest) {
            List<Binding<P>> result = new ArrayList<>(ordered.size());
            for (MutableBinding<P> mutable : ordered) {
                result.add(new Binding<>(mutable.provider,
                        frozenManifest.entries().get(mutable.index), mutable.targetTypes));
            }
            return List.copyOf(result);
        }
    }
}
