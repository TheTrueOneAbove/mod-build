package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.trueoneabove.JayRSkySword;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** Drawing the Flarial / Atlas sword back over the shoulder before the cut: crisp ease-in, then a held tremble. */
public final class SwordClient {
    private SwordClient() {}

    public static final HumanoidModel.ArmPose DRAW = HumanoidModel.ArmPose.create("TRUEONEABOVE_DRAW", false,
            (model, entity, arm) -> {
                float k = Fx.easeOutBack(Math.min(1f, entity.getTicksUsingItem() / 6f));
                float tremble = entity.getTicksUsingItem() >= JayRSkySword.CHARGE ? Mth.sin(entity.tickCount * 2.1f) * 0.03f : 0f;
                if (arm == HumanoidArm.RIGHT) {
                    model.rightArm.xRot = Mth.lerp(k, model.rightArm.xRot, -2.75f) + tremble;
                    model.rightArm.yRot = Mth.lerp(k, model.rightArm.yRot, -0.55f);
                    model.rightArm.zRot = Mth.lerp(k, model.rightArm.zRot, 0.35f);
                } else {
                    model.leftArm.xRot = Mth.lerp(k, model.leftArm.xRot, -2.75f) + tremble;
                    model.leftArm.yRot = Mth.lerp(k, model.leftArm.yRot, 0.55f);
                    model.leftArm.zRot = Mth.lerp(k, model.leftArm.zRot, -0.35f);
                }
            });

    public static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        @Override
        public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
            return entity.isUsingItem() && entity.getUsedItemHand() == hand ? DRAW : null;
        }

        @Override
        public boolean applyForgeHandTransform(PoseStack ps, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                               float pt, float equip, float swing) {
            InteractionHand hand = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            if (!player.isUsingItem() || player.getUsedItemHand() != hand) return false;
            float used = player.getTicksUsingItem() + pt;
            float e = Fx.easeOutBack(Math.min(1f, used / 6f));
            boolean ready = used >= JayRSkySword.CHARGE;
            int side = arm == HumanoidArm.RIGHT ? 1 : -1;
            float t = player.tickCount + pt;
            float sh = ready ? 0.006f : 0f;
            ps.translate(side * (0.56f + 0.12f * e) + Mth.sin(t * 2.7f) * sh, -0.52f + 0.30f * e + Mth.cos(t * 3.1f) * sh,
                    -0.72f + 0.18f * e);
            ps.mulPose(Axis.YP.rotationDegrees(side * 30f * e));
            ps.mulPose(Axis.ZP.rotationDegrees(side * 55f * e));
            ps.mulPose(Axis.XP.rotationDegrees(-20f * e));
            return true;
        }
    };
}
