package com.trueoneabove.net;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Sends the mod's messages (Fabric payloads). */
public final class Channel {
    /** Set by the client entry point: sends a message to the server. */
    public static volatile Consumer<CustomPacketPayload> toServer = p -> {};

    public void send(PacketDistributor.Target target, CustomPacketPayload msg) {
        for (ServerPlayer p : target.players()) {
            if (ServerPlayNetworking.canSend(p, msg.type())) ServerPlayNetworking.send(p, msg);
        }
    }

    public void sendToServer(CustomPacketPayload msg) { toServer.accept(msg); }
}
