package com.trueoneabove.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Illusioner only loops its own OST; our replacement track ends after one play, so restart it. */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.client.illusioner.sound.IllusionerMusicController", remap = false)
public abstract class IllusionerMusicLoopMixin {
    @Shadow(remap = false) private static SoundInstance music;
    @Unique private static int trueoneabove$silent;

    @Inject(method = "tick", at = @At("HEAD"), remap = false)
    private static void trueoneabove$loop(Minecraft client, CallbackInfo ci) {
        if (music == null || client.getSoundManager().isActive(music)) { trueoneabove$silent = 0; return; }
        if (++trueoneabove$silent > 40) { client.getSoundManager().play(music); trueoneabove$silent = 0; }
    }
}
