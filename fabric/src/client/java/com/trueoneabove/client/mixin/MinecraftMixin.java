package com.trueoneabove.client.mixin;

import com.trueoneabove.client.ClientEvents;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While your Gate of Babylon is open the mouse buttons don't use, place or break anything (a click commands it). */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void trueoneabove$attack(CallbackInfoReturnable<Boolean> cir) {
        if (ClientEvents.ForgeBusEvents.onInteract(true)) cir.setReturnValue(false);
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void trueoneabove$use(CallbackInfo ci) {
        if (ClientEvents.ForgeBusEvents.onInteract(true)) ci.cancel();
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void trueoneabove$holdAttack(boolean down, CallbackInfo ci) {
        if (ClientEvents.ForgeBusEvents.onInteract(false)) ci.cancel();
    }
}
