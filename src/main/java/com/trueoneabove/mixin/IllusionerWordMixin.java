package com.trueoneabove.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** On-screen dialogue words: the Illusioner calls you "machine" / "an object"; JayRSky calls you Atlas. */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.client.dialogue.DialogueScript$Word", remap = false)
public abstract class IllusionerWordMixin {
    @Inject(method = "text", at = @At("RETURN"), cancellable = true, remap = false)
    private void trueoneabove$atlas(CallbackInfoReturnable<String> cir) {
        String s = cir.getReturnValue();
        String l = s.toLowerCase(java.util.Locale.ROOT);
        if (l.startsWith("machine") || l.startsWith("object")) cir.setReturnValue("Atlas" + s.substring(l.startsWith("machine") ? 7 : 6));
    }
}
