package com.trueoneabove.mixin;

import com.trueoneabove.client.ClientEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;

/** Being Flarial in first person: the view sits at his eyes, twice a player's height (his body is drawn 2x). */
@Mixin(Camera.class)
public abstract class FlarialCameraMixin {
    @Unique private static Method trueoneabove$setPosition;
    @Unique private static boolean trueoneabove$broken;

    @Inject(method = "m_90575_", at = @At("TAIL"), remap = false) // setup
    private void trueoneabove$hisEyes(BlockGetter level, Entity entity, boolean detached, boolean mirror, float partial, CallbackInfo ci) {
        if (detached || trueoneabove$broken || ClientEvents.standMode()) return;
        Minecraft mc = Minecraft.getInstance();
        if (entity != mc.player || ClientEvents.flarialOf(mc.player) == null) return;
        Camera self = (Camera) (Object) this;
        try {
            if (trueoneabove$setPosition == null)
                trueoneabove$setPosition = ObfuscationReflectionHelper.findMethod(Camera.class, "m_90584_", net.minecraft.world.phys.Vec3.class);
            trueoneabove$setPosition.invoke(self, self.getPosition().add(0.0D, mc.player.getEyeHeight(), 0.0D));
        } catch (ReflectiveOperationException | RuntimeException e) {
            trueoneabove$broken = true; // keep the normal view rather than spam errors
        }
    }
}
