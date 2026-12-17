package com.trueoneabove.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trueoneabove.client.JayRSkyBody;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * JayRSky: the Illusioner's own animated skeleton drives a player body (see JayRSkyBody), in the normal draw and in
 * the mirror attack's body/reflection/shatter (skinTriangles). The texture is the owner's skin (illusioner.png override).
 */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.client.render.skinned.SkinnedModel", remap = false)
public abstract class IllusionerSkinMixin {
    @Shadow(remap = false) public abstract float[] bindBounds();
    // marked by the mesh file: their boss and clone renderers each load their own copy, so loaded().mesh() misses one
    @Unique private boolean trueoneabove$boss;

    @Inject(method = "load", at = @At("RETURN"), remap = false)
    private static void trueoneabove$markBoss(ResourceManager resources, ResourceLocation id, CallbackInfoReturnable<Object> cir) {
        if ("illusioner".equals(id.getNamespace()) && "skmesh/illusioner.skm".equals(id.getPath()))
            ((IllusionerSkinMixin) cir.getReturnValue()).trueoneabove$boss = true;
    }

    @Unique private static final PoseStack trueoneabove$pose = new PoseStack(); // render thread only; reset per part below

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;[FIIIZZ)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void trueoneabove$playerBody(PoseStack.Pose at, VertexConsumer out, float[] mats, int light, int overlay, int color,
                                        boolean mirrored, boolean eachTriangle, CallbackInfo ci) {
        if (mirrored || !trueoneabove$boss) return; // ModelPart can't flip winding: mirror draws keep their mesh
        float a = (color >>> 24) / 255f, r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f;
        PoseStack pose = trueoneabove$pose;
        for (int i = 0; i < 6; i++) {
            pose.last().pose().set(at.pose());
            pose.last().normal().set(at.normal());
            float k = JayRSkyBody.punch(i);
            ModelPart part = JayRSkyBody.part(i);
            // a jabbing arm hangs off the torso like a vanilla player's and thrusts forward, over whatever their clip does
            JayRSkyBody.place(pose, mats, k > 0 ? 1 : i);
            part.xRot = -1.55f * k;
            part.yRot = (i == 2 ? 0.3f : -0.3f) * k;
            part.render(pose, out, light, overlay, r, g, b, a);
            part.xRot = part.yRot = 0;
        }
        ci.cancel();
    }

    @Inject(method = "skinTriangles", at = @At("HEAD"), cancellable = true, remap = false)
    private void trueoneabove$playerTriangles(float[] mats, @Coerce Object sink, CallbackInfo ci) {
        if (!trueoneabove$boss) return;
        try {
            JayRSkyBody.triangles(mats, sink, bindBounds());
            ci.cancel();
        } catch (ReflectiveOperationException e) {
            // their API moved: fall back to their mesh
        }
    }
}
