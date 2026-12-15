package com.darkspirit69.jadebridge.provider;

import com.darkspirit69.jadebridge.effect.EffectClock;
import com.darkspirit69.jadebridge.profile.ProfileCache;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Per-registry lifecycle state shared by stateful providers and their Bukkit listeners. */
public final class ProviderRuntime implements AutoCloseable {
    private final EffectClock effectClock;
    private final ProfileCache profiles;
    private final AtomicBoolean closed = new AtomicBoolean();

    public ProviderRuntime() {
        this(new EffectClock(), new ProfileCache());
    }

    public ProviderRuntime(EffectClock effectClock, ProfileCache profiles) {
        this.effectClock = effectClock;
        this.profiles = profiles;
    }

    public EffectClock effectClock() {
        return effectClock;
    }

    public ProfileCache profiles() {
        return profiles;
    }

    public void playerQuit(UUID playerId) {
        effectClock.clearEntity(playerId);
        profiles.discard(playerId);
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            effectClock.clear();
            profiles.close();
        }
    }
}
