package com.trueoneabove.ability;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/** The server half of one ability: what Alt does with it, and what it does every tick. */
public abstract class Power {
    /** Alt went down (the player wears Atlas armor and isn't on cooldown for this ability). */
    public void press(ServerPlayer p) {}

    /** Every server tick while Alt stays down; held counts from 1. */
    public void hold(ServerPlayer p, int held) {}

    /** Alt came up (or was forced up: a screen opened, the armor came off, a minute passed). */
    public void release(ServerPlayer p, int held) {}

    /** Every server tick, whether or not anyone holds Alt. */
    public void tick(MinecraftServer server) {}

    /** True while this ability keeps its caster from harm (a cinematic, a shield that holds everything off). */
    public boolean protects(Player p, DamageSource src) { return false; }

    /** The player left. */
    public void forget(UUID id) {}

    /** The server is about to stop (worlds still loaded): put back anything taken out of them. */
    public void stopping(MinecraftServer server) {}

    /** A world started or stopped: drop everything. */
    public void reset() {}
}
