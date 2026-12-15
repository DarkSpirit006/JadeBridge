package com.darkspirit69.jadebridge.session;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import com.darkspirit69.jadebridge.Settings;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public final class SessionManager implements Listener {

    private final Map<UUID, JadeSession> sessions = new ConcurrentHashMap<>();
    private final LongAdder totalBlockRequests = new LongAdder();
    private final LongAdder totalEntityRequests = new LongAdder();
    private final LongAdder rejectedRequests = new LongAdder();

    /**
     * Creates or replaces the session for a player that just finished a Jade handshake.
     * Limits are read at establishment time so a config reload applies to new sessions.
     */
    public JadeSession establish(Player player, String protocolVersion, Settings settings) {
        JadeSession session = new JadeSession(
                player.getUniqueId(),
                protocolVersion,
                new RateLimiter(settings.blockRequestLimit()),
                new RateLimiter(settings.entityRequestLimit()));
        sessions.put(player.getUniqueId(), session);
        return session;
    }

    public JadeSession get(Player player) {
        return sessions.get(player.getUniqueId());
    }

    public boolean isJadeClient(Player player) {
        return sessions.containsKey(player.getUniqueId());
    }

    public void countBlockRequest() {
        totalBlockRequests.increment();
    }

    public void countEntityRequest() {
        totalEntityRequests.increment();
    }

    public void countRejected() {
        rejectedRequests.increment();
    }

    public int activeSessions() {
        return sessions.size();
    }

    public long totalBlockRequests() {
        return totalBlockRequests.sum();
    }

    public long totalEntityRequests() {
        return totalEntityRequests.sum();
    }

    public long rejectedRequests() {
        return rejectedRequests.sum();
    }

    public void clearCounters() {
        totalBlockRequests.reset();
        totalEntityRequests.reset();
        rejectedRequests.reset();
    }

    /** Drops active handshake state and counters during plugin shutdown/reload. */
    public void clear() {
        sessions.clear();
        clearCounters();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        sessions.remove(event.getPlayer().getUniqueId());
    }
}
