package com.trueoneabove.mixin;

import com.trueoneabove.client.ClientEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Your own Flarial body is not under your crosshair (your eye is inside it), so you can hit and aim past it. */
@Mixin(LivingEntity.class)
public abstract class FlarialPickMixin {
    @Inject(method = "m_6087_", at = @At("HEAD"), cancellable = true, remap = false) // isPickable
    private void trueoneabove$notMine(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide() || !self.getClass().getName().endsWith("IllusionerEntity")) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && (Object) this != mc.player && ClientEvents.flarialOf(mc.player) == (Object) this) cir.setReturnValue(false);
    }
}
