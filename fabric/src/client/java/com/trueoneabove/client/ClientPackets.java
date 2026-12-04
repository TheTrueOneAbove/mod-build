package com.trueoneabove.client;

import com.trueoneabove.Below;
import com.trueoneabove.Packets;
import com.trueoneabove.Packets.*;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** What the client does with each message from the server. */
public final class ClientPackets {
    private ClientPackets() {}

    public static void register() {
        com.trueoneabove.net.Channel.toServer = ClientPlayNetworking::send;
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(AbilityFx.class), (m, ctx) -> {
            com.trueoneabove.client.ability.AbilityClient.onFx(m);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(GateGo.class), (m, ctx) -> {
            com.trueoneabove.client.GateClient.onGo(m.caster);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(GateStart.class), (m, ctx) -> {
            com.trueoneabove.client.GateClient.onStart(m);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(GateTarget.class), (m, ctx) -> {
            com.trueoneabove.client.GateClient.onTarget(m);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(GateVictims.class), (m, ctx) -> {
            com.trueoneabove.client.GateClient.onVictims(m);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(GateFinale.class), (m, ctx) -> {
            com.trueoneabove.client.GateClient.onFinale(m);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(GateEnd.class), (m, ctx) -> {
            com.trueoneabove.client.GateClient.onEnd(m.caster);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(BelowSync.class), (m, ctx) -> {
            Below.setClient(m.ids, m.awake);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(Debris.class), (m, ctx) -> {
            ClientHooks.onDebris(m);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(Cut.class), (m, ctx) -> {
            ClientHooks.onCut(m);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(WillMenu.class), (m, ctx) -> {
            final boolean full = m.full;
            final List<String> dims = m.dims;
            ClientHooks.onWillMenu(full, dims);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(WhiteHole.class), (m, ctx) -> {
            ClientHooks.onWhiteHole(m.owner, m.x, m.y, m.z, m.lesser, m.active);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(WillChunk.class), (m, ctx) -> {
            ClientHooks.onWillChunk(m.cx, m.cz, m.state);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(Spaghetti.class), (m, ctx) -> {
            final int id = m.id, ticks = m.ticks;
            final double x = m.x, y = m.y, z = m.z;
            ClientHooks.onSpaghetti(id, x, y, z, ticks);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(Empower.class), (m, ctx) -> {
            final UUID id = m.id;
            final int kind = m.kind, ticks = m.ticks;
            ClientHooks.onEmpower(id, kind, ticks);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(DomainStart.class), (m, ctx) -> {
            final UUID id = m.caster;
            final double x = m.x, y = m.y, z = m.z;
            final int dur = m.duration;
            ClientHooks.onDomain(id, x, y, z, dur);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(Ascend.class), (m, ctx) -> {
            final UUID id = m.id;
            final int duration = m.duration;
            ClientHooks.onAscend(id, duration);
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.type(RealityBreak.class), (m, ctx) -> {
            final double x = m.x, y = m.y, z = m.z;
            final UUID who = m.puncher;
            final int size = m.size;
            final float scale = m.scale;
            ClientHooks.onRealityBreak(x, y, z, who, size, scale);
        });
    }
}
