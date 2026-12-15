package com.trueoneabove.mixin;

import com.trueoneabove.FlarialForm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/** A player's Flarial puppet fights the target its owner locked (any mob), never the players around him. */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.boss.illusioner.IllusionerAi", remap = false)
public abstract class IllusionerAiTargetMixin {
    @ModifyVariable(method = "tick(Lnet/minecraft/server/level/ServerLevel;Lcom/fqkeh/illusioner/boss/illusioner/IllusionerEntity;)V",
            at = @At("STORE"), ordinal = 0, remap = false)
    @SuppressWarnings({"rawtypes", "unchecked"})
    private List trueoneabove$targets(List players) {
        List mine = FlarialForm.targets(this);
        return mine == null ? players : mine;
    }
}
