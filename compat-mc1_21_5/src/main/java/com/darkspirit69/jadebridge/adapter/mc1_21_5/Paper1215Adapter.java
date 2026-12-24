package com.darkspirit69.jadebridge.adapter.mc1_21_5;

import com.darkspirit69.jadebridge.adapter.mc1_21_6.Paper1216Adapter;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;

/** Paper 1.21.5 adapter for Jade 18.2.0 legacy server_handshake and request channels. */
public final class Paper1215Adapter extends Paper1216Adapter {

    @Override
    protected String adapterLabel() {
        return "Paper 1.21.5 Jade 18.2.0";
    }

    @Override
    protected String jadeVersionLabel() {
        return "18.2.0";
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
