package com.darkspirit69.jadebridge.adapter.mc1_21_9;

import com.darkspirit69.jadebridge.adapter.mc1_21_6.Paper1216Adapter;
import com.darkspirit69.jadebridge.adapter.mc1_21_9.protocol.Jade20BlockRequestCodec;
import com.darkspirit69.jadebridge.adapter.mc1_21_9.protocol.Jade20EntityRequestCodec;
import net.minecraft.core.RegistryAccess;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;

/** Paper 1.21.9 adapter for Jade 20.1.0 legacy server_handshake and request channels. */
public class Paper1219Adapter extends Paper1216Adapter {

    @Override
    protected String adapterLabel() {
        return "Paper 1.21.9 Jade 20.1.0";
    }

    @Override
    protected String jadeVersionLabel() {
        return "20.1.0";
    }

    @Override
    protected BlockRequestView decodeBlockRequest(byte[] bytes, RegistryAccess registryAccess) {
        Jade20BlockRequestCodec.Request request = Jade20BlockRequestCodec.decode(bytes, registryAccess);
        return new BlockRequestView(request.hit(), request.providerIndices());
    }

    @Override
    protected EntityRequestView decodeEntityRequest(byte[] bytes, RegistryAccess registryAccess) {
        Jade20EntityRequestCodec.Request request = Jade20EntityRequestCodec.decode(bytes, registryAccess);
        return new EntityRequestView(request.entityId(), request.providerIndices());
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
