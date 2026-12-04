package com.trueoneabove.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.trueoneabove.client.PowerItemClient;
import com.trueoneabove.client.SwordClient;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** First-person animations of the Flarial / Atlas swords and items (Forge's applyForgeHandTransform). */
@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
    @Shadow
    public abstract void renderItem(LivingEntity mob, ItemStack stack, ItemDisplayContext type, PoseStack ps,
                                    SubmitNodeCollector collector, int light);

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void trueoneabove$hand(AbstractClientPlayer player, float pt, float xRot, InteractionHand hand, float attack,
                                   ItemStack stack, float inverseArmHeight, PoseStack ps, SubmitNodeCollector collector,
                                   int light, CallbackInfo ci) {
        if (stack.isEmpty() || player.isScoping()) return;
        var item = stack.getItem();
        boolean sword = item instanceof com.trueoneabove.JayRSkySword;
        if (!sword && !(item instanceof com.trueoneabove.PowerItem)) return;
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        ps.pushPose();
        boolean done = sword ? SwordClient.handTransform(ps, player, arm, stack, pt, inverseArmHeight, attack)
                : PowerItemClient.handTransform(ps, player, arm, stack, pt, inverseArmHeight, attack);
        if (done) {
            renderItem(player, stack, arm == HumanoidArm.RIGHT ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                    : ItemDisplayContext.FIRST_PERSON_LEFT_HAND, ps, collector, light);
            ci.cancel();
        }
        ps.popPose();
    }
}
