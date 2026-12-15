package com.trueoneabove.mixin;

import com.trueoneabove.ModContent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Flarial drops a JayRSky armor set on the ground for each player instead of his spell page. */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.encounter.EncounterLoot", remap = false)
public abstract class IllusionerLootMixin {
    // kept in their map so their sendHome also brings unclaimed armor back to the overworld
    @Shadow(remap = false) private Map<UUID, ItemEntity> pages;

    @Inject(method = "drop", at = @At("TAIL"), remap = false)
    private void trueoneabove$armor(ServerLevel level, @Coerce Object boss, List<ServerPlayer> players, CallbackInfo ci) {
        for (ItemEntity page : List.copyOf(pages.values())) {
            page.setItem(new ItemStack(ModContent.FLATLAS_HELMET.get()));
            for (var it : List.of(ModContent.FLATLAS_CHESTPLATE, ModContent.FLATLAS_LEGGINGS, ModContent.FLATLAS_BOOTS)) {
                var v = page.getDeltaMovement();
                ItemEntity e = new ItemEntity(level, page.getX(), page.getY(), page.getZ(), new ItemStack(it.get()),
                        v.x + level.random.nextGaussian() * 0.04, v.y, v.z + level.random.nextGaussian() * 0.04);
                e.setDefaultPickUpDelay();
                e.setUnlimitedLifetime();
                if (level.addFreshEntity(e)) pages.put(e.getUUID(), e);
            }
        }
    }
}
