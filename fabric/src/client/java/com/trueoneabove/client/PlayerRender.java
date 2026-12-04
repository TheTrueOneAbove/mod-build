package com.trueoneabove.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.trueoneabove.TrueOneAboveMod;
import com.trueoneabove.TOAConfig;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

/**
 * How players and other living things are drawn differently: the poses of the ascension, the Gate of Babylon and
 * the domain (drawn as a glowing white figure), TheTrueOneAbove's white glow, and spaghettification.
 *
 * Rendering in 26.2 goes extract (entity -> render state) then submit (render state -> draw), and models are posed
 * from the render state when drawn. So: the pose is worked out at extraction and kept on the render state; the
 * player model applies it after its own animation (see the client mixins).
 */
public final class PlayerRender {
    private PlayerRender() {}

    public static final int GATE = 1, ASCENSION = 2, DOMAIN = 3;

    /** A posed player: which pose, how far into it (k), its clock, and the tint of the white figure. */
    public record Pose(int kind, float k, float age, int tint, float haloScale, float haloY) {}

    public static final RenderStateDataKey<Pose> POSE = RenderStateDataKey.create(() -> "trueoneabove:pose");
    public static final RenderStateDataKey<Boolean> THE_ONE = RenderStateDataKey.create(() -> "trueoneabove:the_one");
    /** Extra transform for the whole body (a hover, or the spaghettification stretch), applied before drawing. */
    public static final RenderStateDataKey<Matrix4f> TRANSFORM = RenderStateDataKey.create(() -> "trueoneabove:transform");

    private static @Nullable Identifier whiteTexture;

    public static Identifier whiteTexture() {
        if (whiteTexture == null) {
            NativeImage img = new NativeImage(64, 64, false);
            img.fillRect(0, 0, 64, 64, 0xFFFFFFFF);
            Identifier id = Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, "white_skin");
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "trueoneabove white skin", img));
            whiteTexture = id;
        }
        return whiteTexture;
    }

    private static int tint(float r, float g, float b) {
        return ARGB.colorFromFloat(1f, r, g, b);
    }

    // ------------------------------------------------------------------ extraction

    /** Player render state: the pose, if any, and the white glow. */
    public static void extractPlayer(AbstractClientPlayer player, AvatarRenderState state, float pt) {
        state.setData(THE_ONE, TrueOneAboveMod.isTheOne(player) && !player.isInvisible());
        state.setData(POSE, null);

        // the Gate of Babylon: TheTrueOneAbove commands it, one arm raised to the sky
        float gatePose = GateClient.pose(player, pt);
        if (gatePose > 0.01f && TrueOneAboveMod.isTheOne(player)) {
            float age = player.tickCount + pt;
            still(state, Mth.rotLerp(pt, player.yBodyRotO, player.yBodyRot), true);
            state.setData(POSE, new Pose(GATE, gatePose, age, tint(0.95f, 0.82f, 1f), 0f, 0f));
            return;
        }
        ClientState.Ascension asc = ClientState.ASCENSIONS.get(player.getUUID());
        if (asc == null) {
            ClientState.Domain dom = ClientState.domainOf(player.getUUID());
            if (dom != null && dom.init && ClientState.tick - dom.start < ClientState.DOMAIN_POSE_TICKS + 2) {
                float age = ClientState.tick - dom.start + pt;
                float open = Fx.spring((age - 44f) / 20f);
                float hover = open * (1f - Fx.smooth((age - 84f) / 6f)) * 0.35f;
                still(state, dom.bodyYaw, true);
                lift(state, hover + Mth.sin(age * 0.12f) * 0.04f * open);
                state.setData(POSE, new Pose(DOMAIN, 1f, age, -1, 0f, 0f));
            }
            return;
        }
        if (!asc.init) return;
        float age = ClientState.tick - asc.start + pt;
        // spring into the pose (a small overshoot as the arms snap wide), ease back out at the end
        float k = Fx.spring(age / 20f) * (1f - Fx.easeInCubic((age - (asc.duration - 16f)) / 16f));
        still(state, asc.bodyYaw, false);
        lift(state, Mth.sin(age * 0.12f) * 0.06f * k);
        float haloScale = 0f, haloY = 0f;
        if (TOAConfig.SHOW_HALO.get()) {
            haloScale = Fx.easeOutBack((age - 6f) / 16f) * (1f - Fx.smooth((age - (asc.duration - 12f)) / 12f));
            haloY = player.getBbHeight() + 0.3f + Mth.sin(age * 0.15f) * 0.03f;
        }
        state.setData(POSE, new Pose(ASCENSION, k, age, tint(0.97f, 0.85f, 1f), haloScale, haloY));
    }

    /** Facing bodyYaw, head straight, not crouching or riding; frozen legs too unless walking is kept. */
    private static void still(HumanoidRenderState state, float bodyYaw, boolean freezeLegs) {
        state.bodyRot = bodyYaw;
        state.yRot = 0f;
        state.xRot = 0f;
        state.attackTime = 0f;
        state.isCrouching = false;
        state.isPassenger = false;
        state.isBaby = false;
        if (freezeLegs) {
            state.walkAnimationPos = 0f;
            state.walkAnimationSpeed = 0f;
        }
    }

    private static void lift(LivingEntityRenderState state, float y) {
        if (Math.abs(y) > 1e-4f) state.setData(TRANSFORM, new Matrix4f().translation(0f, y, 0f));
    }

    /** A held Flarial / Atlas item's third-person arm animation: 1 = sword draw, 2 = channel raise. */
    public record ArmAnim(int kind, net.minecraft.world.entity.HumanoidArm arm, float used) {}

    public static final RenderStateDataKey<ArmAnim> ARM = RenderStateDataKey.create(() -> "trueoneabove:arm");

    private static void extractArm(LivingEntity le, LivingEntityRenderState state, float pt) {
        ArmAnim a = null;
        if (le.isUsingItem()) {
            var item = le.getUseItem().getItem();
            int kind = item instanceof com.trueoneabove.JayRSkySword ? 1 : item instanceof com.trueoneabove.PowerItem ? 2 : 0;
            if (kind != 0) {
                var arm = le.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND ? le.getMainArm() : le.getMainArm().getOpposite();
                a = new ArmAnim(kind, arm, le.getTicksUsingItem());
            }
        }
        state.setData(ARM, a);
    }

    /** After HumanoidModel.setupAnim (mixin). */
    public static void applyArm(net.minecraft.client.model.HumanoidModel<?> model, HumanoidRenderState state) {
        ArmAnim a = state.getData(ARM);
        if (a == null) return;
        if (a.kind() == 1) SwordClient.drawPose(model, a.used(), state.ageInTicks, a.arm());
        else PowerItemClient.raisePose(model, state.ageInTicks, a.arm());
    }

    /** Any living thing: the spaghettification stretch toward a black hole. */
    public static void extractLiving(LivingEntity le, LivingEntityRenderState state, float pt) {
        extractArm(le, state, pt);
        if (!(state instanceof AvatarRenderState)) state.setData(TRANSFORM, null);
        if (ClientState.SPAG.isEmpty()) return;
        ClientState.Spag sp = ClientState.SPAG.get(le.getId());
        if (sp == null) return;
        float k = Fx.clamp01((ClientState.tick - sp.start + pt) / sp.ticks);
        Vec3 pos = le.getPosition(pt);
        float half = le.getBbHeight() * 0.5f;
        double dx = sp.x - pos.x, dy = sp.y - (pos.y + half), dz = sp.z - pos.z;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float ux = 0f, uy = 1f, uz = 0f;
        if (len > 1e-3) { ux = (float) (dx / len); uy = (float) (dy / len); uz = (float) (dz / len); }
        // three beats: the tide takes hold (a shudder, a slight lean), then the body is drawn out into a
        // thinning, twisting strand, and the leading end races ahead into the hole
        float grip = Fx.smooth(k / 0.25f);
        float e = Fx.easeInCubic((k - 0.15f) / 0.85f);
        float shudder = (1f - Fx.smooth((k - 0.2f) / 0.15f)) * grip * 0.05f * Mth.sin((ClientState.tick + pt) * 3.1f);
        float S = 1f + 0.25f * grip + 10f * e;
        float P = (1f / Mth.sqrt(S)) * (1f - 0.7f * e);
        float pull = (float) len * (0.06f * grip + 0.9f * e);
        float d = S - P;
        Matrix4f m = new Matrix4f().translation(ux * pull + shudder, half + uy * pull, uz * pull - shudder);
        // the strand spirals as it stretches
        if (e > 0.001f) m.rotate(new org.joml.Quaternionf().rotateAxis(e * e * 9f, ux, uy, uz));
        m.mul(new Matrix4f(
                P + d * ux * ux, d * ux * uy, d * ux * uz, 0f,
                d * uy * ux, P + d * uy * uy, d * uy * uz, 0f,
                d * uz * ux, d * uz * uy, P + d * uz * uz, 0f,
                0f, 0f, 0f, 1f));
        m.translate(0f, -half, 0f);
        Matrix4f prev = state.getData(TRANSFORM);
        state.setData(TRANSFORM, prev == null ? m : new Matrix4f(m).mul(prev));
    }

    // ------------------------------------------------------------------ submit

    /** Before the body is drawn: push the extra transform (popped by {@link #afterSubmit}) and draw the halo. */
    public static boolean beforeSubmit(LivingEntityRenderState state, PoseStack ps, SubmitNodeCollector collector) {
        Matrix4f m = state.getData(TRANSFORM);
        Pose pose = state.getData(POSE);
        if (m == null && (pose == null || pose.haloScale() < 0.01f)) return false;
        ps.pushPose();
        if (m != null) ps.mulPose(m);
        if (pose != null && pose.haloScale() >= 0.01f) {
            Pose p = pose;
            collector.submitCustomGeometry(ps, FxRenderTypes.GLOW, (at, vc) -> {
                PoseStack hs = new PoseStack();
                hs.last().set(at);
                Fx.halo(hs, vc, p.haloY(), p.haloScale(), p.age(), 1f);
            });
        }
        return true;
    }

    public static void afterSubmit(PoseStack ps) { ps.popPose(); }

    /** A posed player is drawn as a glowing white figure. */
    public static @Nullable RenderType renderType(LivingEntityRenderState state) {
        return state.getData(POSE) != null ? RenderTypes.eyes(whiteTexture()) : null;
    }

    public static int tint(LivingEntityRenderState state, int base) {
        Pose p = state.getData(POSE);
        return p == null ? base : p.tint();
    }

    /** The posed figure is the body alone: no armor, held items or cape. */
    public static boolean hidesLayers(LivingEntityRenderState state) {
        return state.getData(POSE) != null;
    }

    // ------------------------------------------------------------------ the poses

    /** After the model's own animation: bend it into the pose. */
    public static void applyPose(PlayerModel model, AvatarRenderState state) {
        Pose p = state.getData(POSE);
        if (p == null) return;
        float k = p.k(), age = p.age();
        switch (p.kind()) {
            case GATE -> {
                float breathe = Mth.sin(age * 0.08f) * 0.04f;
                model.rightArm.xRot = Mth.lerp(k, model.rightArm.xRot, -2.85f + breathe);
                model.rightArm.yRot = Mth.lerp(k, model.rightArm.yRot, -0.1f);
                model.rightArm.zRot = Mth.lerp(k, model.rightArm.zRot, 0.16f);
                model.leftArm.xRot = Mth.lerp(k, model.leftArm.xRot, -1.38f - breathe);
                model.leftArm.yRot = Mth.lerp(k, model.leftArm.yRot, 0.14f);
                model.leftArm.zRot = Mth.lerp(k, model.leftArm.zRot, -0.08f);
                model.rightLeg.xRot = Mth.lerp(k, model.rightLeg.xRot, 0.10f);
                model.leftLeg.xRot = Mth.lerp(k, model.leftLeg.xRot, -0.04f);
                model.rightLeg.zRot = Mth.lerp(k, model.rightLeg.zRot, 0.04f);
                model.leftLeg.zRot = Mth.lerp(k, model.leftLeg.zRot, -0.04f);
                model.head.xRot = Mth.lerp(k, model.head.xRot, -0.12f);
                model.head.yRot = Mth.lerp(k, model.head.yRot, 0f);
                model.head.zRot = Mth.lerp(k, model.head.zRot, 0f);
            }
            case ASCENSION -> {
                float breathe = Mth.sin(age * 0.1f) * 0.05f;
                // arms spread wide
                model.rightArm.zRot = Mth.lerp(k, model.rightArm.zRot, 1.62f + breathe);
                model.leftArm.zRot = Mth.lerp(k, model.leftArm.zRot, -1.62f - breathe);
                model.rightArm.xRot = Mth.lerp(k, model.rightArm.xRot, 0f);
                model.leftArm.xRot = Mth.lerp(k, model.leftArm.xRot, 0f);
                model.rightArm.yRot = Mth.lerp(k, model.rightArm.yRot, 0f);
                model.leftArm.yRot = Mth.lerp(k, model.leftArm.yRot, 0f);
                // legs straight and together, feet slightly crossed, like Christ on the cross
                model.rightLeg.xRot = Mth.lerp(k, model.rightLeg.xRot, 0.06f);
                model.leftLeg.xRot = Mth.lerp(k, model.leftLeg.xRot, 0.06f);
                model.rightLeg.yRot = Mth.lerp(k, model.rightLeg.yRot, 0.10f);
                model.leftLeg.yRot = Mth.lerp(k, model.leftLeg.yRot, 0.10f);
                model.rightLeg.zRot = Mth.lerp(k, model.rightLeg.zRot, -0.03f);
                model.leftLeg.zRot = Mth.lerp(k, model.leftLeg.zRot, -0.03f);
                // head bowed and tilted to one side
                model.head.xRot = Mth.lerp(k, model.head.xRot, 0.42f);
                model.head.yRot = Mth.lerp(k, model.head.yRot, 0f);
                model.head.zRot = Mth.lerp(k, model.head.zRot, 0.22f);
            }
            case DOMAIN -> {
                // the hand sign snaps into place on a spring, the arms whip open, and everything settles back
                float sign = Fx.spring(age / 20f) * (1f - Fx.smooth((age - 46f) / 14f));
                float open = Fx.spring((age - 44f) / 20f);
                float kk = Fx.spring(age / 14f) * (1f - Fx.easeInCubic((age - 84f) / 6f));
                float tremble = Mth.sin(age * 2.6f) * 0.02f * sign;
                float ax = -1.28f * sign - 0.2f * open;
                float az = -0.5f * sign + 1.2f * open;
                model.rightArm.xRot = Mth.lerp(kk, model.rightArm.xRot, ax + tremble);
                model.leftArm.xRot = Mth.lerp(kk, model.leftArm.xRot, ax - tremble);
                model.rightArm.yRot = Mth.lerp(kk, model.rightArm.yRot, 0f);
                model.leftArm.yRot = Mth.lerp(kk, model.leftArm.yRot, 0f);
                model.rightArm.zRot = Mth.lerp(kk, model.rightArm.zRot, az);
                model.leftArm.zRot = Mth.lerp(kk, model.leftArm.zRot, -az);
                model.rightLeg.zRot = Mth.lerp(kk, model.rightLeg.zRot, -0.06f);
                model.leftLeg.zRot = Mth.lerp(kk, model.leftLeg.zRot, 0.06f);
                model.head.xRot = Mth.lerp(kk, model.head.xRot, 0.4f * sign - 0.15f * open);
                model.head.yRot = Mth.lerp(kk, model.head.yRot, 0f);
                model.head.zRot = Mth.lerp(kk, model.head.zRot, 0.1f * sign);
            }
            default -> {}
        }
        // the sleeves, trousers, jacket and hat are child parts, so they follow
        model.leftSleeve.visible = model.rightSleeve.visible = model.leftPants.visible = model.rightPants.visible = true;
        model.jacket.visible = model.hat.visible = true;
    }

    // ------------------------------------------------------------------ TheTrueOneAbove's white glow

    /** Draws every TheTrueOneAbove player's posed model again in full-bright white. */
    public static final class WhiteLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
        public WhiteLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
            if (!Boolean.TRUE.equals(state.getData(THE_ONE))) return;
            collector.submitModel(getParentModel(), state, poseStack, RenderTypes.eyes(whiteTexture()),
                    Fx.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1, null, 0, null);
        }
    }

    /** Adds the white glow to every player renderer. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void registerLayers() {
        net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback.EVENT.register(
                (type, renderer, helper, context) -> {
                    if (renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer<?> avatar) {
                        helper.register(new WhiteLayer((RenderLayerParent) avatar));
                    }
                });
    }
}
