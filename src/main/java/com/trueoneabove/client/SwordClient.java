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

/**
 * Flarial / Atlas sword animations.
 * Draw: the blade is pulled low and back across the body (an iai stance), with a slow breath while it charges
 * and a fine tremble once it's ready. Release: a fast diagonal follow-through along the slash, then a settle.
 */
public final class SwordClient {
    private SwordClient() {}

    /** Ticks of the first-person follow-through after a cut. */
    private static final float SWING = 7f;

    public static final HumanoidModel.ArmPose DRAW = HumanoidModel.ArmPose.create("TRUEONEABOVE_DRAW", false,
            (model, entity, arm) -> {
                float used = entity.getTicksUsingItem();
                float k = Fx.easeOutBack(Math.min(1f, used / 5f));
                boolean ready = used >= JayRSkySword.CHARGE;
                float breath = Mth.sin(entity.tickCount * 0.25f) * 0.04f;
                float tremble = ready ? Mth.sin(entity.tickCount * 2.3f) * 0.025f : 0f;
                int s = arm == HumanoidArm.RIGHT ? 1 : -1;
                var a = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
                var o = arm == HumanoidArm.RIGHT ? model.leftArm : model.rightArm;
                // sword arm low and drawn back across the hip, blade pointing behind
                a.xRot = Mth.lerp(k, a.xRot, -0.35f + breath) + tremble;
                a.yRot = Mth.lerp(k, a.yRot, s * 0.9f);
                a.zRot = Mth.lerp(k, a.zRot, s * 0.55f);
                // the off hand comes forward to guard
                o.xRot = Mth.lerp(k, o.xRot, -1.15f - breath);
                o.yRot = Mth.lerp(k, o.yRot, s * 0.35f);
                o.zRot = Mth.lerp(k, o.zRot, 0f);
                model.body.yRot = Mth.lerp(k, model.body.yRot, s * 0.3f);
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
            int side = arm == HumanoidArm.RIGHT ? 1 : -1;
            float t = player.tickCount + pt;

            if (player.isUsingItem() && player.getUsedItemHand() == hand) {
                float used = player.getTicksUsingItem() + pt;
                float e = Fx.easeOutBack(Math.min(1f, used / 5f));
                boolean ready = used >= JayRSkySword.CHARGE;
                float breath = Mth.sin(t * 0.25f) * 0.012f;
                float sh = ready ? 0.005f : 0f;
                ps.translate(side * (0.56f + 0.20f * e) + Mth.sin(t * 2.7f) * sh,
                        -0.52f - 0.10f * e + breath + Mth.cos(t * 3.1f) * sh, -0.72f + 0.22f * e);
                ps.mulPose(Axis.YP.rotationDegrees(side * 65f * e));
                ps.mulPose(Axis.ZP.rotationDegrees(side * -25f * e));
                ps.mulPose(Axis.XP.rotationDegrees(-35f * e));
                return true;
            }

            float age = ClientState.tick - ClientState.cutSwingStart + pt;
            if (hand == InteractionHand.MAIN_HAND && age >= 0f && age < SWING) {
                // follow-through: whip across along the slash, overshoot, settle back to rest
                float p = age / SWING;
                float whip = Fx.easeOutCubic(Math.min(1f, p * 2.5f));
                float settle = Fx.smooth((p - 0.45f) / 0.55f);
                float amt = whip * (1f - settle);
                float dir = ClientState.cutSwingSide * side;
                ps.translate(side * 0.56f - dir * 0.35f * amt, -0.52f - 0.15f * amt, -0.72f - 0.1f * amt);
                ps.mulPose(Axis.YP.rotationDegrees(side * (-70f + 140f * whip) * (1f - settle)));
                ps.mulPose(Axis.ZP.rotationDegrees(dir * 40f * amt));
                ps.mulPose(Axis.XP.rotationDegrees(-60f * amt));
                return true;
            }
            return false;
        }
    };
}
