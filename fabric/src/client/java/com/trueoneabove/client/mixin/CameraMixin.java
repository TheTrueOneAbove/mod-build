package com.trueoneabove.client.mixin;

import com.trueoneabove.client.ClientEvents;
import com.trueoneabove.client.event.ViewportEvent;
import net.minecraft.client.Camera;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets the mod turn, roll and zoom the camera (shake, the Gate's camera, arrivals). */
@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow private float xRot;
    @Shadow private float yRot;
    @Shadow @Final private Quaternionf rotation;
    @Shadow @Final private Vector3f forwards;
    @Shadow @Final private Vector3f up;
    @Shadow @Final private Vector3f left;
    @Shadow @Final private static Vector3fc FORWARDS;
    @Shadow @Final private static Vector3fc UP;
    @Shadow @Final private static Vector3fc LEFT;
    @Shadow private int matrixPropertiesDirty;

    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void trueoneabove$angles(float partialTicks, CallbackInfo ci) {
        var ev = new ViewportEvent.ComputeCameraAngles((Camera) (Object) this, partialTicks, yRot, xRot, 0f);
        ClientEvents.ForgeBusEvents.onCameraAngles(ev);
        if (ev.getYaw() != yRot || ev.getPitch() != xRot) setRotation(ev.getYaw(), ev.getPitch());
        if (ev.getRoll() != 0f) {
            rotation.rotateZ(-ev.getRoll() * ((float) Math.PI / 180f));
            FORWARDS.rotate(rotation, forwards);
            UP.rotate(rotation, up);
            LEFT.rotate(rotation, left);
            matrixPropertiesDirty |= 3;
        }
    }

    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void trueoneabove$fov(float partialTicks, CallbackInfoReturnable<Float> cir) {
        var ev = new ViewportEvent.ComputeFov((Camera) (Object) this, partialTicks, cir.getReturnValueF());
        ClientEvents.ForgeBusEvents.onFov(ev);
        cir.setReturnValue((float) ev.getFOV());
    }
}
