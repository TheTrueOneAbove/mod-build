package com.trueoneabove.mixin;

import com.trueoneabove.Events;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void trueoneabove$tick(CallbackInfo ci) {
        if (Events.livingTick((LivingEntity) (Object) this)) ci.cancel();
    }

    @ModifyVariable(method = "actuallyHurt", at = @At("HEAD"), argsOnly = true)
    private float trueoneabove$hurt(float dmg, ServerLevel level, DamageSource source) {
        return Events.hurt((LivingEntity) (Object) this, source, dmg);
    }
}
