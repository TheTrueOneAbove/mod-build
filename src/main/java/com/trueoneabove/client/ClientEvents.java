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
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.Input;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import com.mojang.blaze3d.shaders.FogShape;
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
        public static void registerDimensionEffects(net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
            event.register(com.trueoneabove.ModContent.JAYRSKY_ID, new JayRSkyEffects());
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
                if (!TrueOneAboveMod.isChosen(mc.player)) continue;
                if (mc.player.isShiftKeyDown()) {
                    if (ClientState.domainOf(mc.player.getUUID()) == null) {
                        TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.DomainCast());
                    }
                    continue;
                }
                if (ClientState.punchCooldown <= 0) {
                    ClientState.punchCooldown = 20;
                    mc.player.swing(InteractionHand.MAIN_HAND);
                    TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.RealityPunch());
                }
            }
        }

        @SubscribeEvent
        public static void onMovementInput(MovementInputUpdateEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (ClientState.localAscension(mc) == null && !ClientState.domainLocks(mc)) return;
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
                ClientState.destSent = false;
                if (!ClientState.ASCENSIONS.isEmpty() || !ClientState.HOLES.isEmpty()) ClientState.clear();
                return;
            }
            if (mc.isPaused()) return;
            ClientState.tick++;
            ClientState.decay();

            if (!ClientState.destSent && mc.getConnection() != null) {
                ClientState.destSent = true;
                if (TrueOneAboveMod.isChosen(mc.player)) {
                    TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.SetDestination(ClientHooks.effectiveDestination()));
                }
            }
            // dimension title cards
            var dim = mc.level.dimension();
            if (ClientState.lastDim != null && !dim.equals(ClientState.lastDim)) {
                var id = dim.location();
                if (id.equals(com.trueoneabove.ModContent.JAYRSKY_ID)) {
                    ClientState.arrivalName = "JayRSky"; ClientState.arrivalKind = 1; ClientState.arrivalStart = ClientState.tick;
                } else if (id.getNamespace().equals(com.trueoneabove.Wonderland.NAMESPACE)) {
                    StringBuilder nb = new StringBuilder();
                    for (String part : id.getPath().split("_")) {
                        if (part.isEmpty()) continue;
                        if (nb.length() > 0) nb.append(' ');
                        nb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
                    }
                    ClientState.arrivalName = nb.toString(); ClientState.arrivalKind = 2; ClientState.arrivalStart = ClientState.tick;
                }
            }
            ClientState.lastDim = dim;

            // empowerment bursts and auras
            ClientState.EMPOWERS.removeIf(em -> ClientState.tick - em.start > Fx.EMPOWER_TICKS);
            int auras = 0;
            for (Player ap : mc.level.players()) {
                if (!TrueOneAboveMod.isTheOne(ap) && com.trueoneabove.Powers.hasAuthority(ap)) auras++;
            }
            ClientState.auraCount = auras;
            if ((ClientState.tick % 40) == 0 && !com.trueoneabove.Powers.REMOTE.isEmpty()) {
                long nowMs = System.currentTimeMillis();
                com.trueoneabove.Powers.REMOTE.values().removeIf(end -> end < nowMs);
            }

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
                if (age < 86 && density > 0 && h.gcracks != null && h.gcracks.length > 0 && (age & 3) == 0) {
                    int cn = (int) Math.round(3 * density);
                    for (int i = 0; i < cn; i++) {
                        float[] sg = h.gcracks[mc.level.random.nextInt(h.gcracks.length)];
                        if (sg[6] > Math.min(13f, age * 0.9f)) continue;
                        mc.level.addParticle(ParticleTypes.REVERSE_PORTAL, h.x + sg[3], h.y + sg[4] + 0.1, h.z + sg[5],
                                0, 0.05 + mc.level.random.nextDouble() * 0.08, 0);
                    }
                }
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

            // domains
            ClientState.prevDomainK = ClientState.domainK;
            float bestK = 0f;
            Iterator<ClientState.Domain> di = ClientState.DOMAINS.iterator();
            while (di.hasNext()) {
                ClientState.Domain d = di.next();
                int dt = ClientState.tick - d.start;
                boolean mine = d.caster.equals(mc.player.getUUID());
                if (dt >= d.duration) {
                    if (mine) restoreDomainCamera(mc);
                    di.remove();
                    continue;
                }
                if (!d.init) {
                    d.init = true;
                    Player cp = mc.level.getPlayerByUUID(d.caster);
                    d.bodyYaw = cp != null ? cp.yBodyRot : mc.player.yBodyRot;
                    if (mine) {
                        ClientState.addShake(0.4f);
                        if (TOAConfig.CINEMATIC_CAMERA.get() && ClientState.domainPrevCam == null) {
                            ClientState.domainPrevCam = mc.options.getCameraType();
                            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                        }
                    }
                }
                if (mine && dt == ClientState.DOMAIN_POSE_TICKS) restoreDomainCamera(mc);
                float dist = (float) mc.player.getEyePosition().distanceTo(new Vec3(d.x, d.y, d.z));
                float in = Fx.smooth((Fx.waveRadius(dt) - dist) / 6f);
                float out = 1f - Fx.smooth((dt - (d.duration - 25f)) / 25f);
                bestK = Math.max(bestK, in * out);
                if (dt == 48 && in > 0.3f) {
                    ClientState.addShake(1.5f * in);
                    ClientState.flash(1f, 1f, 0.92f, 0.7f);
                }
                if (mine) {
                    if (dt == 12) { ClientState.addShake(0.6f); ClientState.flash(0.8f, 1f, 0.95f, 0.8f); }
                    if (dt >= 10 && dt < 48) ClientState.addShake(0.05f);
                }
            }
            ClientState.domainK = bestK;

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

        /** Rarity-reveal style cutscene: letterbox, dimmed screen, soft god-rays, the name spelled out in gold. */
        private static void domainCutscene(GuiGraphics g, int w, int h, float t, boolean flashing) {
            float out = 1f - Fx.smooth((t - 112f) / 20f);
            float k = Fx.smooth(t / 12f) * out;
            if (k < 0.01f) return;
            Font font = Minecraft.getInstance().font;

            g.fill(0, 0, w, h, argb(0.42f * k, 0f, 0f, 0f));
            int edge = Math.max(8, h / 3);
            g.fillGradient(0, 0, w, edge, argb(0.65f * k, 0.05f, 0.03f, 0f), 0x00000000);
            g.fillGradient(0, h - edge, w, h, 0x00000000, argb(0.65f * k, 0.05f, 0.03f, 0f));

            // god-rays: soft gold beams fanning out from the centre
            if (t > 8f) {
                float grow = Fx.easeOutCubic((t - 8f) / 30f);
                float ra = Fx.smooth((t - 8f) / 10f) * out * (flashing ? 1f : 0.5f);
                float diag = (float) Math.sqrt((double) w * w + (double) h * h) * 0.5f;
                int n = Fx.q == 0 ? 12 : (Fx.q == 1 ? 18 : 28);
                float spin = t * 0.004f;
                final int beam = Math.max(10, h / 28);
                final int c0 = argb(0.20f * ra, 1f, 0.85f, 0.45f);
                final int c1 = argb(0.11f * ra, 1f, 0.85f, 0.45f);
                final int c2 = argb(0.05f * ra, 1f, 0.85f, 0.45f);
                final float fgrow = grow, fdiag = diag, fspin = spin;
                final int fn = n;
                g.drawManaged(() -> {
                    for (int i = 0; i < fn; i++) {
                        float ang = fspin + i * Mth.TWO_PI / fn;
                        float len = fdiag * fgrow * (0.6f + 0.4f * ((i * 37) % 7) / 6f);
                        int l1 = (int) (len / 3f), l2 = (int) (len * 2f / 3f), l3 = (int) len;
                        if (l1 < 3) continue;
                        g.pose().pushPose();
                        g.pose().translate(w / 2f, h / 2f, 0f);
                        g.pose().mulPose(Axis.ZP.rotation(ang));
                        g.fillGradient(0, -beam, l1, 0, 0x00000000, c0);
                        g.fillGradient(0, 0, l1, beam, c0, 0x00000000);
                        g.fillGradient(l1, -beam, l2, 0, 0x00000000, c1);
                        g.fillGradient(l1, 0, l2, beam, c1, 0x00000000);
                        g.fillGradient(l2, -beam, l3, 0, 0x00000000, c2);
                        g.fillGradient(l2, 0, l3, beam, c2, 0x00000000);
                        g.pose().popPose();
                    }
                });
            }

            // letterbox
            int bar = (int) (h * 0.12f * Fx.easeOutCubic(t / 10f) * out);
            if (bar > 0) {
                g.fill(0, 0, w, bar, 0xFF000000);
                g.fill(0, h - bar, w, h, 0xFF000000);
            }

            // the reveal
            if (t > 28f) {
                float ta = Fx.smooth((t - 28f) / 10f) * out;
                if (ta > 0.1f) {
                    String name = "God's Rule";
                    int shown = Mth.clamp((int) ((t - 30f) / 3f) + 1, 0, name.length());
                    String part = name.substring(0, shown);
                    float pulse = 1f + 0.03f * Mth.sin(t * 0.3f);
                    int tw = font.width(name);
                    float s = Math.min(4.5f, w * 0.8f / Math.max(1, tw));

                    g.pose().pushPose();
                    g.pose().translate(w / 2f, h * 0.42f, 0f);
                    g.pose().scale(s * pulse, s * pulse, 1f);
                    int glowC = argb(0.25f * ta, 1f, 0.8f, 0.3f);
                    g.drawString(font, part, -tw / 2 - 1, 0, glowC, false);
                    g.drawString(font, part, -tw / 2 + 1, 0, glowC, false);
                    g.drawString(font, part, -tw / 2, -1, glowC, false);
                    g.drawString(font, part, -tw / 2, 1, glowC, false);
                    g.drawString(font, part, -tw / 2, 0, argb(ta, 1f, 0.92f, 0.6f), false);
                    g.pose().popPose();

                    int cx = w / 2;
                    int ty = (int) (h * 0.42f);
                    float da = ta * Fx.smooth((t - 36f) / 10f);
                    if (da > 0.05f) {
                        g.pose().pushPose();
                        g.pose().translate(cx, ty - 12f * s * 0.9f - 6f, 0f);
                        g.pose().scale(1.6f, 1.6f, 1f);
                        g.drawCenteredString(font, "DOMAIN EXPANSION", 0, 0, argb(da, 1f, 1f, 1f));
                        g.pose().popPose();
                    }
                    float sa = ta * Fx.smooth((t - 56f) / 12f);
                    if (sa > 0.1f) {
                        g.pose().pushPose();
                        g.pose().translate(cx, ty + 10f * s + 8f, 0f);
                        g.pose().scale(2f, 2f, 1f);
                        g.drawCenteredString(font, "1 in 1,000,000,000", 0, 0, argb(sa, 1f, 0.85f, 0.45f));
                        g.pose().popPose();
                    }
                }
            }
        }

        private static void authorityHud(GuiGraphics g, int w, int ticks, float pt) {
            Font font = Minecraft.getInstance().font;
            Integer kind = ClientState.AURA_KIND.get(Minecraft.getInstance().player.getUUID());
            int k = kind == null ? -1 : kind;
            int accent = k == 0 ? 0xFFFF9A3C : k == 1 ? 0xFF5CD8FF : 0xFFFFD54A;
            float frac = Mth.clamp(ticks / (float) com.trueoneabove.Powers.DURATION, 0f, 1f);
            boolean low = ticks < 200;
            float blink = low ? 0.6f + 0.4f * Mth.sin((ClientState.tick + pt) * 0.5f) : 1f;
            int bw = 150, bx = (w - bw) / 2, by = 22;
            int secs = (ticks + 19) / 20;
            String label = "DIVINE AUTHORITY  " + (secs / 60) + ":" + String.format("%02d", secs % 60);
            g.fill(bx - 4, by - 14, bx + bw + 4, by + 7, 0x66000000);
            g.fill(bx - 4, by - 14, bx + bw + 4, by - 13, 0x40FFFFFF);
            g.drawCenteredString(font, label, w / 2, by - 11, (low ? 0xFFFF6A6A : 0xFFFFFFFF));
            g.fill(bx, by, bx + bw, by + 3, 0x40FFFFFF);
            int fill = (int) (bw * frac);
            int col = ((int) (255 * blink) << 24) | (accent & 0xFFFFFF);
            g.fill(bx, by, bx + fill, by + 3, col);
        }

        /** Cinematic name card on entering JayRSky or a Wonderland dimension. */
        private static void arrivalCard(GuiGraphics g, int w, int h, float t) {
            Font font = Minecraft.getInstance().font;
            float in = Fx.smooth(t / 14f), out = 1f - Fx.smooth((t - 80f) / 28f);
            float k = in * out;
            if (k < 0.01f) return;
            boolean sky = ClientState.arrivalKind == 1;
            float cr = sky ? 0.45f : 0.75f, cg = sky ? 0.85f : 0.55f, cb = 1f;
            int bar = (int) (h * 0.09f * Fx.easeOutCubic(t / 12f) * out);
            if (bar > 0) {
                g.fill(0, 0, w, bar, 0xFF000000);
                g.fill(0, h - bar, w, h, 0xFF000000);
            }
            int edge = h / 3;
            g.fillGradient(0, 0, w, edge, argb(0.35f * k, cr * 0.2f, cg * 0.15f, cb * 0.3f), 0x00000000);
            String name = ClientState.arrivalName;
            int shown = Mth.clamp((int) ((t - 6f) / 2.5f) + 1, 0, name.length());
            float s = Math.min(4f, w * 0.7f / Math.max(1, font.width(name)));
            int tw = font.width(name);
            g.pose().pushPose();
            g.pose().translate(w / 2f, h * 0.36f, 0f);
            g.pose().scale(s, s, 1f);
            String part = name.substring(0, shown);
            int glow = argb(0.3f * k, cr, cg, cb);
            g.drawString(font, part, -tw / 2 - 1, 0, glow, false);
            g.drawString(font, part, -tw / 2 + 1, 0, glow, false);
            g.drawString(font, part, -tw / 2, 1, glow, false);
            g.drawString(font, part, -tw / 2, 0, argb(k, 1f, 1f, 1f), false);
            g.pose().popPose();
            float line = Fx.easeOutCubic((t - 10f) / 25f);
            int lw = (int) (tw * s * 0.6f * line);
            int ly = (int) (h * 0.36f + 10f * s + 4f);
            if (lw > 1) {
                g.fillGradient(w / 2 - lw, ly, w / 2, ly + 1, 0x00FFFFFF, argb(0.9f * k, cr, cg, cb));
                g.fillGradient(w / 2, ly, w / 2 + lw, ly + 1, argb(0.9f * k, cr, cg, cb), 0x00FFFFFF);
            }
            String sub = sky ? "ATLAS  HORIZON" : "WONDERLAND";
            float sa = k * Fx.smooth((t - 22f) / 12f);
            if (sa > 0.05f) {
                g.pose().pushPose();
                g.pose().translate(w / 2f, ly + 8f, 0f);
                g.pose().scale(1.3f, 1.3f, 1f);
                g.drawCenteredString(font, sub, 0, 0, argb(sa, cr, cg, cb));
                g.pose().popPose();
            }
        }

        private static void restoreDomainCamera(Minecraft mc) {
            if (ClientState.domainPrevCam != null) {
                mc.options.setCameraType(ClientState.domainPrevCam);
                ClientState.domainPrevCam = null;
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
        public static void onFog(ViewportEvent.RenderFog event) {
            float k = Mth.lerp((float) event.getPartialTick(), ClientState.prevDomainK, ClientState.domainK);
            if (k < 0.02f) return;
            event.setNearPlaneDistance(Mth.lerp(k, event.getNearPlaneDistance(), 0f));
            event.setFarPlaneDistance(Mth.lerp(k, event.getFarPlaneDistance(), 21f));
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onFogColor(ViewportEvent.ComputeFogColor event) {
            float k = Mth.lerp((float) event.getPartialTick(), ClientState.prevDomainK, ClientState.domainK);
            if (k < 0.02f) return;
            event.setRed(Mth.lerp(k, event.getRed(), 0.92f));
            event.setGreen(Mth.lerp(k, event.getGreen(), 0.82f));
            event.setBlue(Mth.lerp(k, event.getBlue(), 0.60f));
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
            if (mc.player != null) {
                ClientState.Domain cd = ClientState.domainOf(mc.player.getUUID());
                if (cd != null) {
                    float ct = ClientState.tick - cd.start + pt;
                    kick -= 14f * Fx.smooth((ct - 10f) / 30f) * (1f - Fx.smooth((ct - 44f) / 4f));
                    if (ct >= 48f && ct < 66f) {
                        float pk = 1f - (ct - 48f) / 18f;
                        kick += 20f * pk * pk;
                    }
                }
            }
            if (Math.abs(kick) > 0.01f) event.setFOV(event.getFOV() + kick);
        }

        // ------------------------------------------------------------ player render (ascension pose)

        @SubscribeEvent
        public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
            AbstractClientPlayer player = (AbstractClientPlayer) event.getEntity();
            ClientState.Ascension asc = ClientState.ASCENSIONS.get(player.getUUID());
            if (asc == null) {
                ClientState.Domain dom = ClientState.domainOf(player.getUUID());
                if (dom != null && dom.init && ClientState.tick - dom.start < ClientState.DOMAIN_POSE_TICKS + 2) {
                    renderDomainPose(event, player, dom);
                }
                return;
            }
            if (!asc.init) return;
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

        /** The caster's hand sign, then arms thrown wide while hovering as the void opens. */
        private static void renderDomainPose(RenderPlayerEvent.Pre event, AbstractClientPlayer player, ClientState.Domain dom) {
            event.setCanceled(true);
            float pt = event.getPartialTick();
            float age = ClientState.tick - dom.start + pt;
            float sign = Fx.smooth(age / 18f) * (1f - Fx.smooth((age - 46f) / 14f));
            float open = Fx.smooth((age - 44f) / 16f);
            float k = Fx.smooth(age / 10f) * (1f - Fx.smooth((age - 84f) / 6f));
            float hover = open * (1f - Fx.smooth((age - 84f) / 6f)) * 0.35f;

            PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
            PoseStack ps = event.getPoseStack();
            MultiBufferSource buffer = event.getMultiBufferSource();
            float bodyRot = dom.bodyYaw;

            ps.pushPose();
            ps.translate(0.0D, hover + Mth.sin(age * 0.12f) * 0.04f * open, 0.0D);
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(180.0F - bodyRot));
            ps.scale(-0.9375F, -0.9375F, 0.9375F);
            ps.translate(0.0F, -1.501F, 0.0F);

            model.attackTime = 0f;
            model.riding = false;
            model.young = false;
            model.crouching = false;
            model.setAllVisible(true);
            model.setupAnim(player, 0f, 0f, player.tickCount + pt, 0f, 0f);

            float tremble = Mth.sin(age * 2.6f) * 0.02f * sign;
            float ax = -1.28f * sign - 0.2f * open;
            float az = -0.5f * sign + 1.2f * open;
            model.rightArm.xRot = Mth.lerp(k, model.rightArm.xRot, ax + tremble);
            model.leftArm.xRot = Mth.lerp(k, model.leftArm.xRot, ax - tremble);
            model.rightArm.yRot = Mth.lerp(k, model.rightArm.yRot, 0f);
            model.leftArm.yRot = Mth.lerp(k, model.leftArm.yRot, 0f);
            model.rightArm.zRot = Mth.lerp(k, model.rightArm.zRot, az);
            model.leftArm.zRot = Mth.lerp(k, model.leftArm.zRot, -az);
            model.rightLeg.zRot = Mth.lerp(k, model.rightLeg.zRot, -0.06f);
            model.leftLeg.zRot = Mth.lerp(k, model.leftLeg.zRot, 0.06f);
            model.head.xRot = Mth.lerp(k, model.head.xRot, 0.4f * sign - 0.15f * open);
            model.head.yRot = Mth.lerp(k, model.head.yRot, 0f);
            model.head.zRot = Mth.lerp(k, model.head.zRot, 0.1f * sign);
            model.hat.copyFrom(model.head);
            model.rightSleeve.copyFrom(model.rightArm);
            model.leftSleeve.copyFrom(model.leftArm);
            model.rightPants.copyFrom(model.rightLeg);
            model.leftPants.copyFrom(model.leftLeg);
            model.jacket.copyFrom(model.body);

            VertexConsumer vc = buffer.getBuffer(RenderType.eyes(getWhiteTexture()));
            model.renderToBuffer(ps, vc, Fx.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
            ps.popPose();
            ps.popPose();
        }

        // ------------------------------------------------------------ world-space effects

        @SubscribeEvent
        public static void onRenderLevel(RenderLevelStageEvent event) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
            if (ClientState.HOLES.isEmpty() && ClientState.ASCENSIONS.isEmpty() && ClientState.DOMAINS.isEmpty()
                    && ClientState.EMPOWERS.isEmpty() && ClientState.auraCount == 0) return;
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
                Fx.drawAscension(ps, buf, cam, pos.x, pos.y, pos.z, a.startY, ClientState.tick - a.start + pt, a.duration, a.bodyYaw);
            }
            float dk = Mth.lerp(pt, ClientState.prevDomainK, ClientState.domainK);
            for (ClientState.Domain d : ClientState.DOMAINS) {
                if (!d.init) continue;
                Fx.drawDomain(ps, buf, cam, d.x, d.y, d.z, ClientState.tick - d.start + pt, d.duration, dk);
            }
            for (ClientState.Empower em : ClientState.EMPOWERS) {
                Player ep = mc.level.getPlayerByUUID(em.id);
                if (ep == null) continue;
                Vec3 epos = ep.getPosition(pt);
                Fx.drawEmpower(ps, buf, cam, epos.x, epos.y, epos.z, ClientState.tick - em.start + pt, em.kind);
            }
            if (ClientState.auraCount > 0) {
                for (Player ap : mc.level.players()) {
                    if (TrueOneAboveMod.isTheOne(ap) || !com.trueoneabove.Powers.hasAuthority(ap)) continue;
                    if (ap == mc.player && mc.options.getCameraType().isFirstPerson()) continue;
                    Vec3 apos = ap.getPosition(pt);
                    Integer kind = ClientState.AURA_KIND.get(ap.getUUID());
                    Fx.drawAura(ps, buf, cam, apos.x, apos.y, apos.z, ClientState.tick + pt, kind == null ? -1 : kind, 1f);
                }
            }
            buf.endBatch(FxRenderTypes.CORE);
            buf.endBatch(FxRenderTypes.VOID);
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

            // borrowed authority countdown
            Minecraft mca = Minecraft.getInstance();
            if (mca.player != null && !TrueOneAboveMod.isTheOne(mca.player) && com.trueoneabove.ModContent.AUTHORITY.isPresent()) {
                var inst = mca.player.getEffect(com.trueoneabove.ModContent.AUTHORITY.get());
                if (inst != null) authorityHud(g, w, inst.getDuration(), pt);
            }

            // dimension title card
            float at = ClientState.tick - ClientState.arrivalStart + pt;
            if (at >= 0f && at < 110f) arrivalCard(g, w, h, at);

            // caster's cutscene
            Minecraft mcs = Minecraft.getInstance();
            if (mcs.player != null) {
                ClientState.Domain mine = ClientState.domainOf(mcs.player.getUUID());
                if (mine != null && mine.init) {
                    float ct = ClientState.tick - mine.start + pt;
                    if (ct < 135f) domainCutscene(g, w, h, ct, flashing);
                }
            }

            // domain title card
            if (ClientState.domainK > 0.3f) {
                for (ClientState.Domain d : ClientState.DOMAINS) {
                    if (Minecraft.getInstance().player != null && d.caster.equals(Minecraft.getInstance().player.getUUID())) continue;
                    float tt = ClientState.tick - d.start + pt;
                    float ta = Fx.smooth((tt - 40f) / 10f) * (1f - Fx.smooth((tt - 110f) / 30f));
                    if (ta > 0.05f) {
                        net.minecraft.client.gui.Font f = Minecraft.getInstance().font;
                        g.pose().pushPose();
                        g.pose().translate(w / 2f, h * 0.28f, 0f);
                        g.pose().scale(2.6f, 2.6f, 1f);
                        g.drawCenteredString(f, "DOMAIN EXPANSION", 0, 0, argb(ta, 1f, 1f, 1f));
                        g.pose().popPose();
                        g.pose().pushPose();
                        g.pose().translate(w / 2f, h * 0.28f + 30f, 0f);
                        g.pose().scale(1.6f, 1.6f, 1f);
                        g.drawCenteredString(f, "God's Rule", 0, 0, argb(ta, 1f, 0.85f, 0.4f));
                        g.pose().popPose();
                        break;
                    }
                }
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
        }
    }
}
