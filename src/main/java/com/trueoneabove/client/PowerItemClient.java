package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.trueoneabove.PowerItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** Channel animation for Flarial / Atlas: the item is raised to the sky and trembles as it charges. */
public final class PowerItemClient {
    private PowerItemClient() {}

    public static final HumanoidModel.ArmPose RAISE = HumanoidModel.ArmPose.create("TRUEONEABOVE_RAISE", false,
            (model, entity, arm) -> {
                float tremble = Mth.sin(entity.tickCount * 1.7f) * 0.035f;
                if (arm == HumanoidArm.RIGHT) {
                    model.rightArm.xRot = -2.9f + tremble;
                    model.rightArm.yRot = -0.12f;
                    model.rightArm.zRot = 0.06f;
                } else {
                    model.leftArm.xRot = -2.9f + tremble;
                    model.leftArm.yRot = 0.12f;
                    model.leftArm.zRot = -0.06f;
                }
            });

    public static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        @Override
        public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
            return entity.isUsingItem() && entity.getUsedItemHand() == hand ? RAISE : null;
        }

        @Override
        public boolean applyForgeHandTransform(PoseStack ps, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                               float partialTick, float equipProcess, float swingProcess) {
            InteractionHand hand = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            if (!player.isUsingItem() || player.getUsedItemHand() != hand) return false;
            float used = PowerItem.USE_TICKS - (player.getUseItemRemainingTicks() - partialTick + 1f);
            float k = Fx.clamp01(used / PowerItem.USE_TICKS);
            float e = Fx.easeOutBack(Math.min(1f, used / 9f));
            int side = arm == HumanoidArm.RIGHT ? 1 : -1;
            float t = player.tickCount + partialTick;
            float shake = k * k * 0.014f;
            ps.translate(side * (0.56f - 0.40f * e) + Mth.sin(t * 2.3f) * shake,
                    -0.52f + 0.36f * e + Mth.cos(t * 2.9f) * shake, -0.72f - 0.12f * e);
            ps.mulPose(Axis.YP.rotationDegrees(side * (-14f * e + 25f * k * k)));
            ps.mulPose(Axis.ZP.rotationDegrees(side * 8f * e));
            float s = 1f + 0.18f * k;
            ps.scale(s, s, s);
            return true;
        }
    };
}
