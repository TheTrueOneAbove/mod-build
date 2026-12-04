package com.trueoneabove.event;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;

public class TickEvent extends Ev {
    public enum Phase { START, END }
    public final Phase phase;
    protected TickEvent(Phase phase) { this.phase = phase; }

    public static class PlayerTickEvent extends TickEvent {
        public final Player player;
        public PlayerTickEvent(Phase phase, Player p) { super(phase); player = p; }
    }

    public static class ServerTickEvent extends TickEvent {
        private final MinecraftServer server;
        public ServerTickEvent(Phase phase, MinecraftServer s) { super(phase); server = s; }
        public MinecraftServer getServer() { return server; }
    }
}
