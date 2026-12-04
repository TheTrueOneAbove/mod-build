package com.trueoneabove.client.mixin;

import com.trueoneabove.client.TravelNoPause;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void toa$open(Screen screen, CallbackInfo ci) {
        if (screen == null) return;
        Screen out = TravelNoPause.onOpen(screen);
        if (out == screen) return;
        ci.cancel();
        // the replacement is a different class, so it passes straight through on the second call
        if (out != TravelNoPause.CANCEL) ((Gui) (Object) this).setScreen(out);
    }
}
