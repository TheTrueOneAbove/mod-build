package com.trueoneabove.client.mixin;

import com.trueoneabove.client.PlayerRender;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Third-person arm animations of the Flarial / Atlas swords and items. */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void trueoneabove$arm(HumanoidRenderState state, CallbackInfo ci) {
        PlayerRender.applyArm((HumanoidModel<?>) (Object) this, state);
    }
}
