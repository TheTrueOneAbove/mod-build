package com.trueoneabove.event;

public class ServerStoppingEvent extends ServerEvent {
    public ServerStoppingEvent(net.minecraft.server.MinecraftServer s) { super(s); }
}
