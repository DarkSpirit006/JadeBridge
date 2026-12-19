package com.darkspirit69.jadebridge.adapter.mc1_21_7;

import com.darkspirit69.jadebridge.adapter.mc1_21_6.Paper1216Adapter;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;

/**
 * Paper 1.21.7 adapter for Jade 19.1.1 legacy server_handshake and request channels.
 * The adapter body is one physical source shared with the 1.21.6 module (compiled here
 * against the 1.21.7 server API; verifySharedAdapterParity enforces byte-identical
 * output); this class keeps only the 1.21.7 identity, log labels, and event entry points.
 */
public class Paper1217Adapter extends Paper1216Adapter {

    @Override
    protected String adapterLabel() {
        return "Paper 1.21.7 Jade 19.1.1";
    }

    @Override
    protected String jadeVersionLabel() {
        return "19.1.1";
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
