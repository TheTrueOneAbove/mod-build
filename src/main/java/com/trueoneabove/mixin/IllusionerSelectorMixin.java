package com.trueoneabove.mixin;

import com.trueoneabove.FlarialForm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** A player's Flarial body never picks an attack by itself: only what the player casts from the wheel runs. */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.boss.AttackSelector", remap = false)
public abstract class IllusionerSelectorMixin {
    @Inject(method = {"pickNext", "pickEligible"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void trueoneabove$idle(@Coerce Object ctx, List<?> pool, CallbackInfoReturnable<Object> cir) {
        if (FlarialForm.puppetContext(ctx)) cir.setReturnValue(null);
    }
}
