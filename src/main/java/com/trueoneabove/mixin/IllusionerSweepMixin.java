package com.trueoneabove.mixin;

import com.trueoneabove.FlarialForm;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.UUID;

/** Their void sweep deletes anything no encounter owns; while someone is Flarial, his domain is owned. */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.encounter.EncounterOwnership", remap = false)
public abstract class IllusionerSweepMixin {
    @Inject(method = "ownedByRunningEncounter", at = @At("HEAD"), cancellable = true, remap = false)
    private void trueoneabove$keep(Entity e, Set<UUID> running, CallbackInfoReturnable<Boolean> cir) {
        if (FlarialForm.anyActive()) cir.setReturnValue(true);
    }
}
