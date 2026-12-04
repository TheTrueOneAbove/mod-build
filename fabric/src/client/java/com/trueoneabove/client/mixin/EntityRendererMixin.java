package com.trueoneabove.client.mixin;

import com.trueoneabove.client.GateClient;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The people in a Gate's scene are never frustum-culled. */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
    /** Far Wonderland mobs aren't drawn at all (WonderlandRenderCull). */
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void trueoneabove$far(Entity entity, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z,
                                  CallbackInfoReturnable<Boolean> cir) {
        if (com.trueoneabove.client.WonderlandRenderCull.hide(entity)) cir.setReturnValue(false);
    }

    @Inject(method = "affectedByCulling", at = @At("HEAD"), cancellable = true)
    private void trueoneabove$cull(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (GateClient.noCull(entity)) cir.setReturnValue(false);
    }
}
