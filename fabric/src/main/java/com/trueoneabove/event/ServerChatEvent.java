package com.trueoneabove.event;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public class ServerChatEvent extends Ev {
    private final ServerPlayer player;
    private final String raw;
    private Component message;
    public ServerChatEvent(ServerPlayer p, String raw) { player = p; this.raw = raw; }
    public ServerPlayer getPlayer() { return player; }
    public String getRawText() { return raw; }
    public Component getMessage() { return message; }
    /** Replaces what everyone sees. */
    public void setMessage(Component m) { message = m; }
}
