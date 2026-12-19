package com.darkspirit69.jadebridge.adapter.mc1_21_10;

import com.darkspirit69.jadebridge.adapter.mc1_21_9.Paper1219Adapter;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;

/**
 * Paper 1.21.10 adapter for Jade 20.1.0 legacy server_handshake and request channels.
 * The adapter body is one physical source shared with the 1.21.9 module (compiled here
 * against the 1.21.10 server API; verifySharedAdapterParity enforces byte-identical
 * output); this class keeps only the 1.21.10 identity, log labels, and event entry points.
 */
public class Paper12110Adapter extends Paper1219Adapter {

    @Override
    protected String adapterLabel() {
        return "Paper 1.21.10 Jade 20.1.0";
    }

    @Override
    protected String jadeVersionLabel() {
        return "20.1.0";
    }

    @EventHandler
    @Override
    public void onJoin(PlayerJoinEvent event) {
        super.onJoin(event);
    }

    @EventHandler
    @Override
    public void onChannelRegistered(PlayerRegisterChannelEvent event) {
        super.onChannelRegistered(event);
    }

    @EventHandler
    @Override
    public void onQuit(PlayerQuitEvent event) {
        super.onQuit(event);
    }
}
