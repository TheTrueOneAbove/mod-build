package com.trueoneabove.mixin;

import com.trueoneabove.Events;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
public abstract class MobMixin {
    @Inject(method = "finalizeSpawn", at = @At("TAIL"))
    private void trueoneabove$spawned(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason why,
                                      SpawnGroupData data, CallbackInfoReturnable<SpawnGroupData> cir) {
        Events.finalizeSpawn((Mob) (Object) this, level, why);
    }
}
