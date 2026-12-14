package com.trueoneabove.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trueoneabove.client.JayRSkyBody;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * JayRSky: the Illusioner's own animated skeleton drives a player body (see JayRSkyBody), in the normal draw and in
 * the mirror attack's body/reflection/shatter (skinTriangles). The texture is the owner's skin (illusioner.png override).
 */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.client.render.skinned.SkinnedModel", remap = false)
public abstract class IllusionerSkinMixin {
    @Shadow(remap = false) public abstract float[] bindBounds();

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;[FIIIZZ)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void trueoneabove$playerBody(PoseStack.Pose at, VertexConsumer out, float[] mats, int light, int overlay, int color,
                                        boolean mirrored, boolean eachTriangle, CallbackInfo ci) {
        if (mirrored || !JayRSkyBody.isBoss(this)) return; // ModelPart can't flip winding: mirror draws keep their mesh
        float a = (color >>> 24) / 255f, r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f;
        PoseStack pose = new PoseStack();
        for (int i = 0; i < 6; i++) {
            pose.last().pose().set(at.pose());
            pose.last().normal().set(at.normal());
            JayRSkyBody.place(pose, mats, i);
            JayRSkyBody.part(i).render(pose, out, light, overlay, r, g, b, a);
        }
        ci.cancel();
    }

    @Inject(method = "skinTriangles", at = @At("HEAD"), cancellable = true, remap = false)
    private void trueoneabove$playerTriangles(float[] mats, @Coerce Object sink, CallbackInfo ci) {
        if (!JayRSkyBody.isBoss(this)) return;
        try {
            JayRSkyBody.triangles(mats, sink, bindBounds());
            ci.cancel();
        } catch (ReflectiveOperationException e) {
            // their API moved: fall back to their mesh
        }
    }
}
