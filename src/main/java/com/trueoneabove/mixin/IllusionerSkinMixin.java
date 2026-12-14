package com.trueoneabove.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * JayRSky: the Illusioner's own animated skeleton drives a player body. Each player part rides the bind-to-posed
 * matrix of the matching Illusioner joint, so every clip (idle, walk, cast, death...) plays unchanged, and their
 * 2801-vertex CPU skinning is skipped. The texture is the owner's skin (resource pack override of illusioner.png).
 */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.client.render.skinned.SkinnedModel", remap = false)
public abstract class IllusionerSkinMixin {
    // joint indices from illusioner.skm bind-pose bounds; part names from vanilla's player layer
    @Unique private static final int[] trueoneabove$JOINTS = {15, 7, 11, 8, 2, 4};
    @Unique private static final String[] trueoneabove$PARTS = {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg"};
    @Unique private static ModelPart[] trueoneabove$parts;

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;[FIIIZZ)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void trueoneabove$playerBody(PoseStack.Pose at, VertexConsumer out, float[] mats, int light, int overlay, int color,
                                        boolean mirrored, boolean eachTriangle, CallbackInfo ci) {
        if (mirrored || this != trueoneabove$boss()) return; // ModelPart can't flip winding: mirror draws keep their mesh
        if (trueoneabove$parts == null) {
            ModelPart root = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER);
            ModelPart[] parts = new ModelPart[6];
            for (int i = 0; i < 6; i++) parts[i] = root.getChild(trueoneabove$PARTS[i]);
            trueoneabove$parts = parts;
        }
        float a = (color >>> 24) / 255f, r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f;
        PoseStack pose = new PoseStack();
        for (int i = 0; i < 6; i++) {
            int o = trueoneabove$JOINTS[i] * 12;
            pose.last().pose().set(at.pose());
            pose.last().normal().set(at.normal());
            pose.scale(1.25f, 1.25f, 1.25f); // their renderer scales 1.5: 1.5 x 1.25 = 2x a player
            Matrix4f joint = new Matrix4f(mats[o], mats[o + 4], mats[o + 8], 0, mats[o + 1], mats[o + 5], mats[o + 9], 0,
                    mats[o + 2], mats[o + 6], mats[o + 10], 0, mats[o + 3], mats[o + 7], mats[o + 11], 1);
            pose.last().pose().mul(joint);
            pose.last().normal().mul(new Matrix3f(joint));
            pose.translate(0, 1.5f, 0); // player model pixels -> mesh space, as vanilla's entity renderer does
            pose.scale(-1f, -1f, 1f);
            trueoneabove$parts[i].render(pose, out, light, overlay, r, g, b, a);
        }
        ci.cancel();
    }

    @Unique private static java.lang.reflect.Method trueoneabove$loaded, trueoneabove$mesh;

    // not cached: a resource reload (e.g. enabling the skin pack) builds a new renderer with a new mesh
    @Unique
    private static Object trueoneabove$boss() {
        try {
            if (trueoneabove$mesh == null) {
                Class<?> c = Class.forName("com.fqkeh.illusioner.client.illusioner.render.IllusionerRenderer");
                trueoneabove$loaded = c.getMethod("loaded");
                trueoneabove$mesh = c.getMethod("mesh");
            }
            Object r = trueoneabove$loaded.invoke(null);
            return r == null ? null : trueoneabove$mesh.invoke(r);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
