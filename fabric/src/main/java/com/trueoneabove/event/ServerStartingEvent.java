package com.trueoneabove.event;

public class ServerStartingEvent extends ServerEvent {
    public ServerStartingEvent(net.minecraft.server.MinecraftServer s) { super(s); }
}
