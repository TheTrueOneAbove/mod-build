package com.trueoneabove.mixin;

import com.trueoneabove.FlarialForm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** A player's Flarial body never reacts with an attack by itself either. */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.boss.trigger.TriggerRegistry", remap = false)
public abstract class IllusionerTriggerMixin {
    @Inject(method = "evaluate", at = @At("HEAD"), cancellable = true, remap = false)
    private void trueoneabove$idle(@Coerce Object ctx, List<?> triggers, CallbackInfoReturnable<Object> cir) {
        if (FlarialForm.puppetContext(ctx)) cir.setReturnValue(null);
    }
}
