package com.trueoneabove.mixin;

import com.trueoneabove.client.ClientEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** His attack visuals draw only inside his domain; while you are Flarial (or his stand) they draw wherever you are. */
@Pseudo
@Mixin(targets = "com.fqkeh.illusioner.client.illusioner.prism.PrismRenderer")
public abstract class FlarialPrismMixin {
    private static final ResourceKey<Level> VOID = ResourceKey.create(Registries.DIMENSION, new ResourceLocation("illusioner", "corrupted_void"));

    @Redirect(method = "render", remap = false, at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
            target = "Lcom/fqkeh/illusioner/world/ModDimensions;CORRUPTED_VOID:Lnet/minecraft/resources/ResourceKey;", remap = false))
    private static ResourceKey<Level> trueoneabove$anyDimension() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null && (ClientEvents.standMode() || ClientEvents.flarialOf(mc.player) != null)) return mc.level.dimension();
        return VOID; // interned: same instance as theirs, so their == check is unchanged
    }
}
