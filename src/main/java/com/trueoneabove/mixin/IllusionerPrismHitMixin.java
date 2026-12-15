package com.trueoneabove.mixin;

import com.trueoneabove.FlarialForm;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** His prism volleys only damage players; let a player's Flarial hit the mob they locked too. */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.boss.illusioner.prism.PrismField", remap = false)
public abstract class IllusionerPrismHitMixin {
    @Inject(method = "hurtPlayers", at = @At("HEAD"), remap = false)
    private static void trueoneabove$mobs(ServerLevel level, @Coerce Object volley, LivingEntity boss, float partial, CallbackInfo ci) {
        FlarialForm.prismHit(level, volley, boss, partial);
    }
}
