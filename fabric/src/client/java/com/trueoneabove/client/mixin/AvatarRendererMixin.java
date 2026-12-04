package com.trueoneabove.client.mixin;

import com.trueoneabove.client.PlayerRender;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Works out each player's pose (ascension, Gate, domain) and glow for this frame. */
@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"))
    private void trueoneabove$pose(Avatar entity, AvatarRenderState state, float pt, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player) PlayerRender.extractPlayer(player, state, pt);
    }
}
