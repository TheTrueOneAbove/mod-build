package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * The Illusioner's boss drawn as a player wearing the owner's skin (bundled from NameMC), 1.5x tall, with a glowing outline so he shows against the dark arena.
 * The Illusioner's own renderer is still built (by reflection) because its mirror and rift effects look it up.
 */
final class JayRSkyBossRenderer extends EntityRenderer<LivingEntity> {
    private static final ResourceLocation SKIN = new ResourceLocation("trueoneabove", "textures/entity/jayrsky_boss.png");
    private static final float SCALE = 1.5f * 0.9375f; // boss scale x vanilla player scale
    private final EntityRenderer<LivingEntity> original;
    private final PlayerModel<LivingEntity> model;

    @SuppressWarnings("unchecked")
    JayRSkyBossRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        try {
            original = (EntityRenderer<LivingEntity>) Class.forName("com.fqkeh.illusioner.client.illusioner.render.IllusionerRenderer")
                    .getConstructor(EntityRendererProvider.Context.class).newInstance(ctx);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not build the Illusioner's renderer", e);
        }
        model = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
        shadowRadius = 0.75f;
    }

    @Override
    public boolean shouldRender(LivingEntity e, Frustum frustum, double x, double y, double z) {
        return original.shouldRender(e, frustum, x, y, z);
    }

    @Override
    public void render(LivingEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!e.hasGlowingTag()) e.setGlowingTag(true); // client-side only: white outline in the dark void
        float body = Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180f - body));
        pose.scale(-SCALE, -SCALE, SCALE);
        pose.translate(0, -1.501f, 0);
        model.attackTime = e.getAttackAnim(pt);
        model.setupAnim(e, e.walkAnimation.position(pt), e.walkAnimation.speed(pt), e.tickCount + pt,
                Mth.rotLerp(pt, e.yHeadRotO, e.yHeadRot) - body, Mth.lerp(pt, e.xRotO, e.getXRot()));
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)), light,
                LivingEntityRenderer.getOverlayCoords(e, 0f), 1f, 1f, 1f, 1f);
        pose.popPose();
        super.render(e, yaw, pt, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(LivingEntity e) {
        return SKIN;
    }
}
