package com.trueoneabove.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

public class LivingHurtEvent extends Ev {
    private final LivingEntity entity;
    private final DamageSource source;
    private float amount;
    public LivingHurtEvent(LivingEntity e, DamageSource s, float a) { entity = e; source = s; amount = a; }
    public LivingEntity getEntity() { return entity; }
    public DamageSource getSource() { return source; }
    public float getAmount() { return amount; }
    public void setAmount(float a) { amount = a; }
}
