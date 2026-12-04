package com.trueoneabove.client.mixin;

import com.trueoneabove.client.ClientEvents;
import com.trueoneabove.client.GateClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The mod's screen effects go over the HUD; while the Gate directs the camera they replace it. */
@Mixin(Hud.class)
abstract class HudMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void trueoneabove$before(GuiGraphicsExtractor g, DeltaTracker dt, CallbackInfo ci) {
        float pt = dt.getGameTimeDeltaPartialTick(false);
        ClientEvents.ForgeBusEvents.onGuiPre(g, pt);
        if (GateClient.hidesHud()) {
            ClientEvents.ForgeBusEvents.onGui(g, pt);
            ci.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void trueoneabove$after(GuiGraphicsExtractor g, DeltaTracker dt, CallbackInfo ci) {
        ClientEvents.ForgeBusEvents.onGui(g, dt.getGameTimeDeltaPartialTick(false));
    }
}
