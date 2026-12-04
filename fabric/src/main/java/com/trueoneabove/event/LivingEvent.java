package com.trueoneabove.event;

import net.minecraft.world.entity.LivingEntity;

public class LivingEvent extends Ev {
    private final LivingEntity entity;
    public LivingEvent(LivingEntity e) { entity = e; }
    public LivingEntity getEntity() { return entity; }

    public static class LivingTickEvent extends LivingEvent {
        public LivingTickEvent(LivingEntity e) { super(e); }
    }
}
