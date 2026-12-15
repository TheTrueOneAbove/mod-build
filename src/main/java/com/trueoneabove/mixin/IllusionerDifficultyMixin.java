package com.trueoneabove.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Flarial is harder: scales the player's own illusioner.properties values (read once by the boss at class load). */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.config.IllusionerConfig", remap = false)
public abstract class IllusionerDifficultyMixin {
    // both sides run this, so server and client tempo still match (the Illusioner disconnects on a mismatch)
    @Inject(method = "tempo", at = @At("RETURN"), cancellable = true, remap = false)
    private void trueoneabove$tempo(CallbackInfoReturnable<Double> cir) {
        cir.setReturnValue(Math.min(4.0, cir.getReturnValue() * 1.3));
    }

    @Inject(method = "nearToleranceTicks", at = @At("RETURN"), cancellable = true, remap = false)
    private void trueoneabove$near(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(Math.min(cir.getReturnValue(), 20));
    }

    @Inject(method = "damageMultiplier", at = @At("RETURN"), cancellable = true, remap = false)
    private void trueoneabove$damage(CallbackInfoReturnable<Double> cir) {
        cir.setReturnValue(cir.getReturnValue() * 1.25);
    }
}
