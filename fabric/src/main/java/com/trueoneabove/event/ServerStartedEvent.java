package com.trueoneabove.event;

public class ServerStartedEvent extends ServerEvent {
    public ServerStartedEvent(net.minecraft.server.MinecraftServer s) { super(s); }
}
