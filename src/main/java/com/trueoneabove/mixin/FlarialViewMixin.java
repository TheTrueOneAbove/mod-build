package com.trueoneabove.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.trueoneabove.client.ClientEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Being Flarial in first person: your eyes are his, so his body is not drawn for you (his renderer skips RenderLivingEvent). */
@Mixin(EntityRenderDispatcher.class)
public abstract class FlarialViewMixin {
    @Inject(method = "m_114384_", at = @At("HEAD"), cancellable = true, remap = false) // render
    private void trueoneabove$hideOwnBody(Entity e, double x, double y, double z, float yaw, float partial, PoseStack pose,
                                          MultiBufferSource buffers, int light, CallbackInfo ci) {
        com.trueoneabove.client.JayRSkyBody.track(e, partial);
        if (!e.getClass().getName().endsWith("IllusionerEntity") || ClientEvents.standMode()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.options.getCameraType().isFirstPerson() && ClientEvents.flarialOf(mc.player) == e) ci.cancel();
    }
}
