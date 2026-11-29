package com.trueoneabove.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trueoneabove.Packets;
import com.trueoneabove.TOAConfig;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.Input;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public class ClientEvents {
    public static final String CATEGORY = "key.categories.trueoneabove";

    public static final KeyMapping PUNCH_KEY = new KeyMapping(
            "key.trueoneabove.reality_punch", GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY);
    public static final KeyMapping MENU_KEY = new KeyMapping(
            "key.trueoneabove.menu", GLFW.GLFW_KEY_LEFT_ALT, CATEGORY);

    /** Rise profile of "Let there be light" (client ticks). */
    private static final int RISE_START = 20;
    private static final int RISE_TICKS = 150;
    private static final double RISE_HEIGHT = 34.0D;

    private static ResourceLocation whiteTexture = null;

    public static ResourceLocation getWhiteTexture() {
        if (whiteTexture == null) {
            NativeImage img = new NativeImage(64, 64, false);
            img.fillRect(0, 0, 64, 64, 0xFFFFFFFF);
            ResourceLocation id = new ResourceLocation(TrueOneAboveMod.MODID, "white_skin");
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
            whiteTexture = id;
        }
        return whiteTexture;
    }

    private static int argb(float a, float r, float g, float b) {
        int ia = Mth.clamp((int) (a * 255f), 0, 255);
        int ir = Mth.clamp((int) (r * 255f), 0, 255);
        int ig = Mth.clamp((int) (g * 255f), 0, 255);
        int ib = Mth.clamp((int) (b * 255f), 0, 255);
        return (ia << 24) | (ir << 16) | (ig << 8) | ib;
    }

    /** Draws every player's already-posed model again in full-bright white (the "TheTrueOneAbove" look). */
    public static class WhiteLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public WhiteLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                           AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (player.isInvisible() || !TrueOneAboveMod.isChosen(player)) return;
            getParentModel().renderToBuffer(poseStack, buffer.getBuffer(RenderType.eyes(getWhiteTexture())),
                    Fx.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    @Mod.EventBusSubscriber(modid = TrueOneAboveMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(PUNCH_KEY);
            event.register(MENU_KEY);
        }

        @SubscribeEvent
        public static void addLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                PlayerRenderer renderer = event.getSkin(skin);
                if (renderer != null) renderer.addLayer(new WhiteLayer(renderer));
            }
        }
    }

    @Mod.EventBusSubscriber(modid = TrueOneAboveMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static class ForgeBusEvents {

        // ------------------------------------------------------------ input

        @SubscribeEvent
        public static void onKey(InputEvent.Key event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) return;
            while (MENU_KEY.consumeClick()) {
                mc.setScreen(new ModMenuScreen());
            }
            while (PUNCH_KEY.consumeClick()) {
                if (ClientState.punchCooldown <= 0 && TrueOneAboveMod.isChosen(mc.player)) {
                    ClientState.punchCooldown = 20;
                    mc.player.swing(InteractionHand.MAIN_HAND);
                    TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.RealityPunch());
                }
            }
        }

        @SubscribeEvent
        public static void onMovementInput(MovementInputUpdateEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (ClientState.localAscension(mc) == null) return;
            Input in = event.getInput();
            in.up = false; in.down = false; in.left = false; in.right = false;
            in.jumping = false; in.shiftKeyDown = false;
            in.forwardImpulse = 0f; in.leftImpulse = 0f;
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientState.clear();
        }

        // ------------------------------------------------------------ per-tick logic

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                if (!ClientState.ASCENSIONS.isEmpty() || !ClientState.HOLES.isEmpty()) ClientState.clear();
                return;
            }
            if (mc.isPaused()) return;
            ClientState.tick++;
            ClientState.decay();

            int ql = Mth.clamp(TOAConfig.QUALITY.get(), 0, 2);
            ClientState.quality = ql;
            Fx.q = ql;
            double density = TOAConfig.PARTICLES.get() * ClientState.particleScale();

            // holes: expire + particles being sucked in
            Iterator<ClientState.Hole> hi = ClientState.HOLES.iterator();
            while (hi.hasNext()) {
                ClientState.Hole h = hi.next();
                int age = ClientState.tick - h.start;
                if (age > 102) { hi.remove(); continue; }
                if (age < 86 && density > 0) {
                    int n = (age & 1) == 0 ? (int) Math.round(4 * density) : 0;
                    for (int i = 0; i < n; i++) {
                        double ax = mc.level.random.nextGaussian(), ay = mc.level.random.nextGaussian(), az = mc.level.random.nextGaussian();
                        double len = Math.sqrt(ax * ax + ay * ay + az * az) + 1e-6;
                        double d = 4.0 + mc.level.random.nextDouble() * 3.5;
                        double ux = ax / len, uy = ay / len, uz = az / len;
                        mc.level.addParticle(ParticleTypes.END_ROD, h.x + ux * d, h.y + uy * d, h.z + uz * d,
                                -ux * 0.28, -uy * 0.28, -uz * 0.28);
                    }
                }
            }

            // ascensions
            Iterator<Map.Entry<UUID, ClientState.Ascension>> it = ClientState.ASCENSIONS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, ClientState.Ascension> entry = it.next();
                ClientState.Ascension a = entry.getValue();
                Player p = mc.level.getPlayerByUUID(entry.getKey());
                int t = ClientState.tick - a.start;
                boolean local = p != null && p == mc.player;

                if (t >= a.duration || p == null && t > 5) {
                    if (local) endLocalAscension(mc);
                    it.remove();
                    continue;
                }
                if (p == null) continue;
                if (!a.init) { a.init = true; a.startY = p.getY(); a.bodyYaw = p.yBodyRot; }

                // rising golden motes
                if (density > 0 && t > 4) {
                    int n = (int) Math.round(3 * density);
                    for (int i = 0; i < n; i++) {
                        double ang = mc.level.random.nextDouble() * Math.PI * 2;
                        double rad = 0.4 + mc.level.random.nextDouble() * 0.9;
                        mc.level.addParticle(ParticleTypes.END_ROD,
                                p.getX() + Math.cos(ang) * rad, p.getY() + mc.level.random.nextDouble() * 2.2,
                                p.getZ() + Math.sin(ang) * rad, 0, 0.06 + mc.level.random.nextDouble() * 0.05, 0);
                    }
                }

                if (local) {
                    if (t < RISE_START + 5) ClientState.addShake(0.04f + 0.012f * t);
                    if (t == RISE_START) { ClientState.addShake(0.7f); ClientState.flash(0.5f, 1f, 0.85f, 0.4f); }
                    if (t == a.duration - 32) { ClientState.addShake(1.1f); ClientState.flash(1.0f, 1f, 1f, 1f); }

                    float u = Fx.clamp01((t + 1 - RISE_START) / (float) RISE_TICKS);
                    double target = a.startY + RISE_HEIGHT * Fx.smoother(u);
                    p.setNoGravity(true);
                    p.fallDistance = 0f;
                    p.setDeltaMovement(0.0D, target - p.getY(), 0.0D);

                    // slow cinematic orbit: turn the (front-view) camera around the body
                    if (TOAConfig.CINEMATIC_CAMERA.get()) {
                        float yaw = a.bodyYaw + Mth.lerp(Fx.smoother((t - 6f) / 170f), -38f, 38f);
                        p.yRotO = p.getYRot();
                        p.setYRot(yaw);
                        p.setYHeadRot(yaw);
                    }
                }
            }
        }

        private static void endLocalAscension(Minecraft mc) {
            if (mc.player != null) mc.player.setNoGravity(false);
            if (ClientState.prevCamera != null) {
                mc.options.setCameraType(ClientState.prevCamera);
                ClientState.prevCamera = null;
            }
        }

        // ------------------------------------------------------------ camera

        @SubscribeEvent
        public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
            float pt = (float) event.getPartialTick();
            float s = Mth.lerp(pt, ClientState.prevShake, ClientState.shake) * TOAConfig.SHAKE.get().floatValue();
            if (s < 0.001f) return;
            float t = ClientState.tick + pt;
            event.setPitch(event.getPitch() + Mth.sin(t * 1.7f) * s * 1.6f);
            event.setYaw(event.getYaw() + Mth.cos(t * 1.3f) * s * 1.6f);
            event.setRoll(event.getRoll() + Mth.sin(t * 2.3f) * s * 2.4f);
        }

        @SubscribeEvent
        public static void onFov(ViewportEvent.ComputeFov event) {
            float pt = (float) event.getPartialTick();
            float kick = Mth.lerp(pt, ClientState.prevFovKick, ClientState.fovKick);
            Minecraft mc = Minecraft.getInstance();
            ClientState.Ascension a = ClientState.localAscension(mc);
            if (a != null) {
                float t = ClientState.tick - a.start + pt;
                float rise = Fx.smooth((t - RISE_START) / RISE_TICKS);
                float out = 1f - Fx.smooth((t - (a.duration - 20f)) / 20f);
                kick += 12f * rise * out;
            }
            if (Math.abs(kick) > 0.01f) event.setFOV(event.getFOV() + kick);
        }

        // ------------------------------------------------------------ player render (ascension pose)

        @SubscribeEvent
        public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
            AbstractClientPlayer player = (AbstractClientPlayer) event.getEntity();
            ClientState.Ascension asc = ClientState.ASCENSIONS.get(player.getUUID());
            if (asc == null || !asc.init) return;
            event.setCanceled(true);

            float pt = event.getPartialTick();
            float age = ClientState.tick - asc.start + pt;
            float k = Fx.smooth(age / 16f) * (1f - Fx.smooth((age - (asc.duration - 16f)) / 16f));

            PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
            PoseStack ps = event.getPoseStack();
            MultiBufferSource buffer = event.getMultiBufferSource();

            float bodyRot = asc.bodyYaw;
            float headRot = bodyRot;
            float headPitch = 0f;
            float limbSwingAmount = player.walkAnimation.speed(pt);
            float limbSwing = player.walkAnimation.position(pt);
            float ageInTicks = player.tickCount + pt;

            ps.pushPose();
            ps.translate(0.0D, Mth.sin(age * 0.12f) * 0.06f * k, 0.0D);

            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(180.0F - bodyRot));
            ps.scale(-0.9375F, -0.9375F, 0.9375F);
            ps.translate(0.0F, -1.501F, 0.0F);

            model.attackTime = 0f;
            model.riding = false;
            model.young = false;
            model.crouching = false;
            model.setAllVisible(true);
            model.setupAnim(player, limbSwing, limbSwingAmount, ageInTicks, headRot - bodyRot, headPitch);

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
            model.hat.copyFrom(model.head);
            model.rightSleeve.copyFrom(model.rightArm);
            model.leftSleeve.copyFrom(model.leftArm);
            model.rightPants.copyFrom(model.rightLeg);
            model.leftPants.copyFrom(model.leftLeg);
            model.jacket.copyFrom(model.body);

            VertexConsumer vc = buffer.getBuffer(RenderType.eyes(getWhiteTexture()));
            model.renderToBuffer(ps, vc, Fx.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1.0F, 0.97F, 0.85F, 1.0F);
            ps.popPose();

            if (TOAConfig.SHOW_HALO.get()) {
                float haloScale = Fx.easeOutBack((age - 6f) / 16f) * (1f - Fx.smooth((age - (asc.duration - 12f)) / 12f));
                float y = player.getBbHeight() + 0.3f + Mth.sin(age * 0.15f) * 0.03f;
                Fx.halo(ps, buffer.getBuffer(FxRenderTypes.GLOW), y, haloScale, age, 1f);
            }
            ps.popPose();
        }

        // ------------------------------------------------------------ world-space effects

        @SubscribeEvent
        public static void onRenderLevel(RenderLevelStageEvent event) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
            if (ClientState.HOLES.isEmpty() && ClientState.ASCENSIONS.isEmpty()) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;

            PoseStack ps = event.getPoseStack();
            Camera cam = event.getCamera();
            float pt = event.getPartialTick();
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();

            for (ClientState.Hole h : ClientState.HOLES) {
                Vec3 pp = null;
                if (h.puncher != null && ClientState.tick - h.start < 10) {
                    Player who = mc.level.getPlayerByUUID(h.puncher);
                    if (who != null) pp = who.getPosition(pt).add(0.0D, 1.3D, 0.0D);
                }
                Fx.drawHole(ps, buf, cam, h, ClientState.tick - h.start + pt, pp);
            }
            for (Map.Entry<UUID, ClientState.Ascension> e : ClientState.ASCENSIONS.entrySet()) {
                ClientState.Ascension a = e.getValue();
                if (!a.init) continue;
                Player p = mc.level.getPlayerByUUID(e.getKey());
                if (p == null) continue;
                Vec3 pos = p.getPosition(pt);
                Fx.drawAscension(ps, buf, cam, pos.x, pos.y, pos.z, a.startY, ClientState.tick - a.start + pt, a.duration);
            }
            buf.endBatch(FxRenderTypes.CORE);
            buf.endBatch(FxRenderTypes.GLOW);
        }

        // ------------------------------------------------------------ screen effects

        @SubscribeEvent
        public static void onGui(RenderGuiEvent.Post event) {
            GuiGraphics g = event.getGuiGraphics();
            int w = g.guiWidth(), h = g.guiHeight();
            float pt = event.getPartialTick();
            boolean flashing = TOAConfig.FLASH_EFFECTS.get();

            // anime-style impact frame
            int ft = ClientState.tick - ClientState.impactStart;
            if (flashing && ft >= 0 && ft < 5) {
                int[] cols = {0xFFFFFFFF, 0xB8000000, 0xA0FFFFFF, 0x78000000, 0x50FFFFFF};
                g.fill(0, 0, w, h, cols[ft]);
            }

            float a = Mth.lerp(pt, ClientState.prevFlashA, ClientState.flashA) * (flashing ? 1f : 0.2f);
            if (a > 0.01f) {
                g.fill(0, 0, w, h, argb(a, ClientState.flashR, ClientState.flashG, ClientState.flashB));
            }

            // dark-purple vignette while a rift is close to the camera
            Minecraft mcv = Minecraft.getInstance();
            if (mcv.player != null && !ClientState.HOLES.isEmpty()) {
                float best = 0f;
                for (ClientState.Hole hh : ClientState.HOLES) {
                    double dx = hh.x - mcv.player.getX(), dy = hh.y - mcv.player.getEyeY(), dz = hh.z - mcv.player.getZ();
                    float near = 1f - Fx.clamp01((float) (Math.sqrt(dx * dx + dy * dy + dz * dz) - 2f) / 12f);
                    float life = 1f - Fx.smooth((ClientState.tick - hh.start - 80f) / 20f);
                    best = Math.max(best, near * life);
                }
                if (best > 0.02f) {
                    int edge = Math.min(w, h) / 3;
                    int top = argb(0.55f * best, 0.25f, 0.02f, 0.4f);
                    g.fillGradient(0, 0, w, edge, top, 0x00000000);
                    g.fillGradient(0, h - edge, w, h, 0x00000000, top);
                }
            }

            // shattered-glass overlay
            float age = ClientState.tick - ClientState.shatterStart + pt;
            if (age >= 0f && age < 55f && ClientState.shatter.length > 0) {
                float grow = Fx.easeOutCubic(age / 5f);
                float alpha = 1f - Fx.smooth((age - 25f) / 30f);
                float diag = (float) Math.sqrt((double) w * w + (double) h * h) * 0.5f;
                int coreCol = argb(0.95f * alpha, 1f, 1f, 1f);
                int glowCol = argb(0.35f * alpha, 0.75f, 0.35f, 1f);
                g.drawManaged(() -> {
                    for (float[] ln : ClientState.shatter) {
                        float ox = w * 0.5f + Mth.cos(ln[4]) * ln[3] * diag;
                        float oy = h * 0.5f + Mth.sin(ln[4]) * ln[3] * diag;
                        int len = (int) (ln[1] * diag * grow);
                        if (len < 2) continue;
                        g.pose().pushPose();
                        g.pose().translate(ox, oy, 0f);
                        g.pose().mulPose(Axis.ZP.rotation(ln[0]));
                        g.fill(0, -2, len, 3, glowCol);
                        g.fill(0, 0, len, (int) Math.max(1f, ln[2]), coreCol);
                        g.pose().popPose();
                    }
                });
            }
        }
    }
}
