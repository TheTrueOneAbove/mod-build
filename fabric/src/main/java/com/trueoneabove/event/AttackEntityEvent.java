package com.trueoneabove.event;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public class AttackEntityEvent extends Ev {
    private final Player player;
    private final Entity target;
    public AttackEntityEvent(Player p, Entity t) { player = p; target = t; }
    public Player getEntity() { return player; }
    public Entity getTarget() { return target; }
}
