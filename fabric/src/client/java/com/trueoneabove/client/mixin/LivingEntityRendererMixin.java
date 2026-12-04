package com.trueoneabove.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.trueoneabove.client.PlayerRender;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Spaghettification, the posed players' hover and halo, and the posed players drawn as white figures. */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    @Unique private static final ThreadLocal<java.util.ArrayDeque<Boolean>> PUSHED = ThreadLocal.withInitial(java.util.ArrayDeque::new);

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void trueoneabove$extract(LivingEntity entity, LivingEntityRenderState state, float pt, CallbackInfo ci) {
        PlayerRender.extractLiving(entity, state, pt);
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"))
    private void trueoneabove$before(LivingEntityRenderState state, PoseStack ps, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        PUSHED.get().push(PlayerRender.beforeSubmit(state, ps, collector));
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("TAIL"))
    private void trueoneabove$after(LivingEntityRenderState state, PoseStack ps, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        Boolean pushed = PUSHED.get().poll();
        if (Boolean.TRUE.equals(pushed)) PlayerRender.afterSubmit(ps);
    }

    @Inject(method = "getRenderType", at = @At("RETURN"), cancellable = true)
    private void trueoneabove$renderType(LivingEntityRenderState state, boolean visible, boolean transparent, boolean glowing,
                                         CallbackInfoReturnable<RenderType> cir) {
        RenderType white = PlayerRender.renderType(state);
        if (white != null && visible) cir.setReturnValue(white);
    }

    @Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true)
    private void trueoneabove$tint(LivingEntityRenderState state, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(PlayerRender.tint(state, cir.getReturnValueI()));
    }

    @Inject(method = "shouldRenderLayers", at = @At("RETURN"), cancellable = true)
    private void trueoneabove$layers(LivingEntityRenderState state, CallbackInfoReturnable<Boolean> cir) {
        if (PlayerRender.hidesLayers(state)) cir.setReturnValue(false);
    }
}
