package com.trueoneabove.mixin;

import com.trueoneabove.Events;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void trueoneabove$name(CallbackInfoReturnable<Component> cir) {
        cir.setReturnValue(Events.displayName((Player) (Object) this, cir.getReturnValue()));
    }
}
