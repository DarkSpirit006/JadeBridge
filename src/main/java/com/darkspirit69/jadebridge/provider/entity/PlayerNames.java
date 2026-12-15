package com.darkspirit69.jadebridge.provider.entity;

import com.darkspirit69.jadebridge.profile.ProfileCache;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.Util;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/** Stateless Paper lookup adapter; all cache/in-flight mutable state lives in {@link ProfileCache}. */
public final class PlayerNames {
    private PlayerNames() {
    }

    @Nullable
    public static String lookup(ProfileCache cache, MinecraftServer server, UUID uuid) {
        String name = cache.get(uuid);
        if (name != null) {
            return name;
        }
        name = server.services().nameToIdCache().get(uuid)
                .map((@NonNull NameAndId profile) -> profile.name())
                .orElse(null);
        if (name != null) {
            cache.store(uuid, name);
            return name;
        }
        long token = cache.beginFetch(uuid);
        if (token != 0L) {
            CompletableFuture.runAsync(
                    () -> server.services().profileResolver().fetchById(uuid).ifPresentOrElse(
                            profile -> cache.completeFetch(uuid, token, profile.name()),
                            () -> cache.completeFetch(uuid, token, null)),
                    Util.backgroundExecutor()).whenComplete((ignored, failure) -> {
                        if (failure != null) {
                            cache.completeFetch(uuid, token, null);
                        }
                    });
        }
        return null;
    }
}
