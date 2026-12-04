package com.trueoneabove.event;

import java.util.ArrayList;
import java.util.Collection;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;

public class LivingDropsEvent extends Ev {
    private final LivingEntity entity;
    private final DamageSource source;
    private final Collection<ItemEntity> drops = new ArrayList<>();
    public LivingDropsEvent(LivingEntity e, DamageSource s) { entity = e; source = s; }
    public LivingEntity getEntity() { return entity; }
    public DamageSource getSource() { return source; }
    /** Extra drops to add (spawned after the handlers run). */
    public Collection<ItemEntity> getDrops() { return drops; }
}
