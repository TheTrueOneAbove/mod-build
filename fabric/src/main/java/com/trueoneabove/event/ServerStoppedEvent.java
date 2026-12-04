package com.trueoneabove.event;

public class ServerStoppedEvent extends ServerEvent {
    public ServerStoppedEvent(net.minecraft.server.MinecraftServer s) { super(s); }
}
