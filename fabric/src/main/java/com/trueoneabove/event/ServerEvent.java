package com.trueoneabove.event;

import net.minecraft.server.MinecraftServer;

/** Server lifecycle events. */
public class ServerEvent extends Ev {
    private final MinecraftServer server;
    public ServerEvent(MinecraftServer s) { server = s; }
    public MinecraftServer getServer() { return server; }
}
