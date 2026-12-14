package com.trueoneabove.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trueoneabove.client.JayRSkyBossRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Illusioner's dimension-opening intro draws its own mesh; draw JayRSky's player body instead. Skipped when the Illusioner isn't installed. */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.client.illusioner.render.IllusionerRenderer", remap = false)
public abstract class IllusionerRiftMixin {
    @Inject(method = "writeRiftMesh", at = @At("HEAD"), cancellable = true, remap = false)
    private void trueoneabove$jayrsky(PoseStack.Pose pose, VertexConsumer out, float age, float speech, float lookYaw, float lookPitch, CallbackInfo ci) {
        JayRSkyBossRenderer.drawRift(pose, out, age);
        ci.cancel();
    }
}
