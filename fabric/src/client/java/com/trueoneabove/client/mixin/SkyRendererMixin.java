package com.trueoneabove.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.trueoneabove.client.JayRSkyRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** JayRSky has its own sky: it replaces the sky disc, and the sun, moon, stars, sunrise and dark disc are skipped. */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    private static boolean toa$jayrsky() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && com.trueoneabove.ModContent.isJayRSky(mc.level);
    }

    @Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
    private void toa$sky(int skyColor, CallbackInfo ci) {
        if (!toa$jayrsky()) return;
        ci.cancel();
        Minecraft mc = Minecraft.getInstance();
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        JayRSkyRenderer.render(mc.level.getGameTime() % 2400000L + pt);
    }

    @Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true)
    private void toa$sunrise(PoseStack ps, float sunAngle, int color, CallbackInfo ci) {
        if (toa$jayrsky()) ci.cancel();
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
    private void toa$sun(CallbackInfo ci) {
        if (toa$jayrsky()) ci.cancel();
    }

    @Inject(method = "renderDarkDisc", at = @At("HEAD"), cancellable = true)
    private void toa$dark(CallbackInfo ci) {
        if (toa$jayrsky()) ci.cancel();
    }
}
