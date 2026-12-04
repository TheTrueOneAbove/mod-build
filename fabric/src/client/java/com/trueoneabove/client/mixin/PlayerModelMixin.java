package com.trueoneabove.client.mixin;

import com.trueoneabove.client.PlayerRender;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bends the player model into the mod's poses after its own animation. */
@Mixin(PlayerModel.class)
abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void trueoneabove$pose(AvatarRenderState state, CallbackInfo ci) {
        PlayerRender.applyPose((PlayerModel) (Object) this, state);
    }
}
