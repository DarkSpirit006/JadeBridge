package com.darkspirit69.jadebridge.adapter.mc1_21_3;

import com.darkspirit69.jadebridge.adapter.mc1_21_6.Paper1216PingAdapter;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;

/** Paper 1.21.3 adapter for Jade 16.0.4 legacy server_ping_v1 and request channels. */
public final class Paper1213LegacyAdapter extends Paper1216PingAdapter {

    @Override
    protected String adapterLabel() {
        return "Paper 1.21.3 Jade 16.0.4";
    }

    @Override
    protected String jadeVersionLabel() {
        return "16.0.4";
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
