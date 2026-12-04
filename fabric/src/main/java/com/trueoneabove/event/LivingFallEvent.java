package com.trueoneabove.event;

import net.minecraft.world.entity.LivingEntity;

public class LivingFallEvent extends Ev {
    private final LivingEntity entity;
    public LivingFallEvent(LivingEntity e) { entity = e; }
    public LivingEntity getEntity() { return entity; }
}
