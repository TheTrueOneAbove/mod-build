package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Allocation-free procedural geometry for the ascension and reality-break effects. */
public final class Fx {
    private Fx() {}

    public static final int FULL_BRIGHT = 15728880;

    private static final float[] GOLD = {1.00f, 0.80f, 0.25f};
    private static final float[] WHITE = {1.00f, 1.00f, 1.00f};
    private static final float[] MAGENTA = {0.90f, 0.22f, 1.00f};
    private static final float[] CYAN = {0.25f, 0.85f, 1.00f};
    private static final float[] PURPLE = {0.55f, 0.15f, 0.95f};

    // ---------------------------------------------------------------- math helpers

    public static float clamp01(float x) { return x < 0f ? 0f : (x > 1f ? 1f : x); }

    public static float smooth(float x) { x = clamp01(x); return x * x * (3f - 2f * x); }

    public static float smoother(float x) { x = clamp01(x); return x * x * x * (x * (x * 6f - 15f) + 10f); }

    public static float easeOutCubic(float x) { x = clamp01(x); float t = 1f - x; return 1f - t * t * t; }

    public static float easeOutBack(float x) {
        x = clamp01(x);
        float c1 = 1.70158f, c3 = c1 + 1f, t = x - 1f;
        return 1f + c3 * t * t * t + c1 * t * t;
    }

    // ---------------------------------------------------------------- quad emission

    private static final float[] Q = new float[28];

    private static void set(int i, float x, float y, float z, float r, float g, float b, float a) {
        int o = i * 7;
        Q[o] = x; Q[o + 1] = y; Q[o + 2] = z; Q[o + 3] = r; Q[o + 4] = g; Q[o + 5] = b; Q[o + 6] = a;
    }

    /** Position-colour quad, emitted with both windings so back-face culling never hides it. */
    private static void flushPC(VertexConsumer vc, Matrix4f m) {
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 4; k++) {
                int o = (pass == 0 ? k : 3 - k) * 7;
                vc.vertex(m, Q[o], Q[o + 1], Q[o + 2]).color(Q[o + 3], Q[o + 4], Q[o + 5], Q[o + 6]).endVertex();
            }
        }
    }

    /** Entity-format quad (for RenderType.eyes / entityTranslucent), both windings. */
    private static void flushEntity(VertexConsumer vc, PoseStack.Pose pose) {
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 4; k++) {
                int o = (pass == 0 ? k : 3 - k) * 7;
                vc.vertex(m, Q[o], Q[o + 1], Q[o + 2]).color(Q[o + 3], Q[o + 4], Q[o + 5], Q[o + 6])
                        .uv(0.5f, 0.5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT)
                        .normal(n, 0f, 1f, 0f).endVertex();
            }
        }
    }

    // ---------------------------------------------------------------- primitives

    private static final int ST = 14, SL = 24;
    private static final float[][][] SPH = new float[ST + 1][SL + 1][3];

    static {
        for (int i = 0; i <= ST; i++) {
            float phi = Mth.PI * i / ST;
            for (int j = 0; j <= SL; j++) {
                float th = Mth.TWO_PI * j / SL;
                SPH[i][j][0] = Mth.sin(phi) * Mth.cos(th);
                SPH[i][j][1] = Mth.cos(phi);
                SPH[i][j][2] = Mth.sin(phi) * Mth.sin(th);
            }
        }
    }

    private static void sphere(VertexConsumer vc, PoseStack.Pose pose, float r,
                               float cr, float cg, float cb, float ca, boolean entity) {
        for (int i = 0; i < ST; i++) {
            for (int j = 0; j < SL; j++) {
                float[] a = SPH[i][j], b = SPH[i][j + 1], c = SPH[i + 1][j + 1], d = SPH[i + 1][j];
                set(0, a[0] * r, a[1] * r, a[2] * r, cr, cg, cb, ca);
                set(1, b[0] * r, b[1] * r, b[2] * r, cr, cg, cb, ca);
                set(2, c[0] * r, c[1] * r, c[2] * r, cr, cg, cb, ca);
                set(3, d[0] * r, d[1] * r, d[2] * r, cr, cg, cb, ca);
                if (entity) flushEntity(vc, pose); else flushPC(vc, pose.pose());
            }
        }
    }

    /** Annulus in the plane spanned by axes A and B, colour/alpha gradient from inner to outer edge. */
    private static void ringAxes(VertexConsumer vc, Matrix4f m,
                                 float ax, float ay, float az, float bx, float by, float bz,
                                 float r0, float r1, int seg, float spin,
                                 float[] c0, float a0, float[] c1, float a1) {
        for (int i = 0; i < seg; i++) {
            float t0 = spin + i * Mth.TWO_PI / seg, t1 = spin + (i + 1) * Mth.TWO_PI / seg;
            float co0 = Mth.cos(t0), si0 = Mth.sin(t0), co1 = Mth.cos(t1), si1 = Mth.sin(t1);
            set(0, (ax * co0 + bx * si0) * r0, (ay * co0 + by * si0) * r0, (az * co0 + bz * si0) * r0, c0[0], c0[1], c0[2], a0);
            set(1, (ax * co0 + bx * si0) * r1, (ay * co0 + by * si0) * r1, (az * co0 + bz * si0) * r1, c1[0], c1[1], c1[2], a1);
            set(2, (ax * co1 + bx * si1) * r1, (ay * co1 + by * si1) * r1, (az * co1 + bz * si1) * r1, c1[0], c1[1], c1[2], a1);
            set(3, (ax * co1 + bx * si1) * r0, (ay * co1 + by * si1) * r0, (az * co1 + bz * si1) * r0, c0[0], c0[1], c0[2], a0);
            flushPC(vc, m);
        }
    }

    private static void column(VertexConsumer vc, Matrix4f m, float r, int seg, float y0, float y1,
                               float[] c, float a0, float a1) {
        for (int i = 0; i < seg; i++) {
            float t0 = i * Mth.TWO_PI / seg, t1 = (i + 1) * Mth.TWO_PI / seg;
            float x0 = Mth.cos(t0) * r, z0 = Mth.sin(t0) * r, x1 = Mth.cos(t1) * r, z1 = Mth.sin(t1) * r;
            set(0, x0, y0, z0, c[0], c[1], c[2], a0);
            set(1, x1, y0, z1, c[0], c[1], c[2], a0);
            set(2, x1, y1, z1, c[0], c[1], c[2], a1);
            set(3, x0, y1, z0, c[0], c[1], c[2], a1);
            flushPC(vc, m);
        }
    }

    // ---------------------------------------------------------------- halo (player-space, RenderType.eyes)

    public static void halo(PoseStack ps, VertexConsumer vc, float y, float scale, float age, float alpha) {
        if (scale < 0.01f || alpha < 0.01f) return;
        ps.pushPose();
        ps.translate(0f, y, 0f);
        ps.mulPose(Axis.XP.rotationDegrees(7f));
        ps.mulPose(Axis.YP.rotationDegrees(age * 3f));
        ps.scale(scale, scale, scale);
        PoseStack.Pose pose = ps.last();

        float shimmer = 0.9f + 0.1f * Mth.sin(age * 0.35f);
        float a = alpha * shimmer;
        float R = 0.46f, r = 0.34f, h = 0.035f;
        int seg = 40;
        for (int i = 0; i < seg; i++) {
            float t0 = i * Mth.TWO_PI / seg, t1 = (i + 1) * Mth.TWO_PI / seg;
            float c0 = Mth.cos(t0), s0 = Mth.sin(t0), c1 = Mth.cos(t1), s1 = Mth.sin(t1);
            // top and bottom faces (hot inner edge -> gold outer edge)
            for (int face = 0; face < 2; face++) {
                float yy = face == 0 ? h : -h;
                set(0, c0 * r, yy, s0 * r, 1f, 0.95f, 0.7f, a);
                set(1, c0 * R, yy, s0 * R, GOLD[0], GOLD[1], GOLD[2], a);
                set(2, c1 * R, yy, s1 * R, GOLD[0], GOLD[1], GOLD[2], a);
                set(3, c1 * r, yy, s1 * r, 1f, 0.95f, 0.7f, a);
                flushEntity(vc, pose);
            }
            // outer and inner walls
            set(0, c0 * R, -h, s0 * R, GOLD[0], GOLD[1], GOLD[2], a);
            set(1, c1 * R, -h, s1 * R, GOLD[0], GOLD[1], GOLD[2], a);
            set(2, c1 * R, h, s1 * R, GOLD[0], GOLD[1], GOLD[2], a);
            set(3, c0 * R, h, s0 * R, GOLD[0], GOLD[1], GOLD[2], a);
            flushEntity(vc, pose);
            set(0, c0 * r, -h, s0 * r, 1f, 0.95f, 0.7f, a);
            set(1, c1 * r, -h, s1 * r, 1f, 0.95f, 0.7f, a);
            set(2, c1 * r, h, s1 * r, 1f, 0.95f, 0.7f, a);
            set(3, c0 * r, h, s0 * r, 1f, 0.95f, 0.7f, a);
            flushEntity(vc, pose);
            // soft outer glow
            set(0, c0 * R, 0f, s0 * R, GOLD[0], GOLD[1], GOLD[2], a * 0.30f);
            set(1, c0 * (R + 0.2f), 0f, s0 * (R + 0.2f), GOLD[0], GOLD[1], GOLD[2], 0f);
            set(2, c1 * (R + 0.2f), 0f, s1 * (R + 0.2f), GOLD[0], GOLD[1], GOLD[2], 0f);
            set(3, c1 * R, 0f, s1 * R, GOLD[0], GOLD[1], GOLD[2], a * 0.30f);
            flushEntity(vc, pose);
            set(0, c0 * r, 0f, s0 * r, GOLD[0], GOLD[1], GOLD[2], a * 0.30f);
            set(1, c0 * (r - 0.14f), 0f, s0 * (r - 0.14f), GOLD[0], GOLD[1], GOLD[2], 0f);
            set(2, c1 * (r - 0.14f), 0f, s1 * (r - 0.14f), GOLD[0], GOLD[1], GOLD[2], 0f);
            set(3, c1 * r, 0f, s1 * r, GOLD[0], GOLD[1], GOLD[2], a * 0.30f);
            flushEntity(vc, pose);
        }
        ps.popPose();
    }

    // ---------------------------------------------------------------- pillar of light

    public static void drawPillar(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam,
                                  double px, double pz, double groundY, double playerY, float age, int duration) {
        float fadeIn = smooth(age / 10f);
        float fadeOut = 1f - smooth((age - (duration - 14f)) / 14f);
        float alpha = fadeIn * fadeOut;
        if (alpha < 0.01f) return;

        Vec3 c = cam.getPosition();
        VertexConsumer vc = buf.getBuffer(RenderType.lightning());
        ps.pushPose();
        ps.translate(px - c.x, -c.y, pz - c.z);
        Matrix4f m = ps.last().pose();

        float yb = (float) groundY - 0.5f, yp = (float) playerY, yt = yp + 60f;
        float pulse = 1f + 0.10f * Mth.sin(age * 0.45f);
        // outer haze, mid beam, hot core
        column(vc, m, 1.05f * pulse, 20, yb, yp, GOLD, 0.05f * alpha, 0.22f * alpha);
        column(vc, m, 1.05f * pulse, 20, yp, yt, GOLD, 0.22f * alpha, 0f);
        column(vc, m, 0.62f * pulse, 20, yb, yp, GOLD, 0.10f * alpha, 0.50f * alpha);
        column(vc, m, 0.62f * pulse, 20, yp, yt, GOLD, 0.50f * alpha, 0f);
        column(vc, m, 0.26f, 16, yb, yp, WHITE, 0.2f * alpha, 0.9f * alpha);
        column(vc, m, 0.26f, 16, yp, yt, WHITE, 0.9f * alpha, 0f);

        // ground shockwave at the start
        if (age < 26f) {
            float t = age / 26f;
            float rr = 1f + 12f * easeOutCubic(t);
            ps.pushPose();
            ps.translate(0f, (float) groundY + 0.06f, 0f);
            ringAxes(vc, ps.last().pose(), 1, 0, 0, 0, 0, 1, rr - 0.5f, rr + 0.25f, 48, 0f,
                    GOLD, 0f, WHITE, (1f - t) * 0.9f);
            ringAxes(vc, ps.last().pose(), 1, 0, 0, 0, 0, 1, rr - 1.6f, rr - 0.5f, 48, 0f,
                    GOLD, 0f, GOLD, (1f - t) * 0.35f);
            ps.popPose();
        }
        ps.popPose();
    }

    // ---------------------------------------------------------------- reality hole

    public static void drawHole(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam,
                                ClientState.Hole h, float age, ResourceLocation white) {
        final float life = 100f;
        if (age < 0f || age > life + 2f) return;

        Vec3 c = cam.getPosition();
        float rx = (float) (h.x - c.x), ry = (float) (h.y - c.y), rz = (float) (h.z - c.z);

        float rmax = 2.4f;
        float appear = easeOutBack(age / 9f);
        float collapse = clamp01((age - 86f) / 14f);
        float R = rmax * appear * (1f - collapse * collapse) * (1f + 0.035f * Mth.sin(age * 0.9f));
        float fade = 1f - smooth((age - 80f) / 20f);
        float intro = clamp01(age / 6f);

        Vector3f left = cam.getLeftVector(), up = cam.getUpVector(), look = cam.getLookVector();
        float rgx = -left.x(), rgy = -left.y(), rgz = -left.z();
        float upx = up.x(), upy = up.y(), upz = up.z();
        float spin = age * 0.18f;

        VertexConsumer core = buf.getBuffer(RenderType.entityTranslucent(white));
        VertexConsumer add = buf.getBuffer(RenderType.lightning());

        ps.pushPose();
        ps.translate(rx, ry, rz);

        // 1. black event horizon
        if (R > 0.02f) sphere(core, ps.last(), R, 0f, 0f, 0f, 1f, true);

        // 2. wide soft glow, pushed slightly behind so the core occludes it
        ps.pushPose();
        ps.translate(look.x() * 0.7f, look.y() * 0.7f, look.z() * 0.7f);
        ringAxes(add, ps.last().pose(), rgx, rgy, rgz, upx, upy, upz, R * 0.9f, R * 6.5f, 40, 0f,
                PURPLE, 0.42f * intro * fade, MAGENTA, 0f);
        ps.popPose();

        Matrix4f m = ps.last().pose();

        // 3. photon ring hugging the horizon
        if (R > 0.05f) {
            ringAxes(add, m, rgx, rgy, rgz, upx, upy, upz, R * 0.97f, R * 1.45f, 48, spin,
                    WHITE, 0.95f * fade, MAGENTA, 0f);
            ringAxes(add, m, rgx, rgy, rgz, upx, upy, upz, R * 1.0f, R * 1.06f, 48, spin,
                    WHITE, 1f * fade, WHITE, 1f * fade);
            sphere(add, ps.last(), R * 1.07f, 0.8f, 0.3f, 1f, 0.16f * fade, false);
        }

        // 4. tilted accretion disc + spiral arms
        if (R > 0.05f) {
            ps.pushPose();
            ps.mulPose(Axis.XP.rotationDegrees(62f));
            ps.mulPose(Axis.ZP.rotationDegrees(18f));
            Matrix4f dm = ps.last().pose();
            ringAxes(add, dm, 1, 0, 0, 0, 0, 1, R * 1.15f, R * 3.4f, 56, spin * 0.6f,
                    GOLD, 0.85f * fade, MAGENTA, 0f);
            ringAxes(add, dm, 1, 0, 0, 0, 0, 1, R * 1.12f, R * 1.35f, 56, 0f,
                    WHITE, 0.9f * fade, GOLD, 0.3f * fade);

            int armSegs = 22;
            for (int arm = 0; arm < 4; arm++) {
                float prevX = 0, prevZ = 0, prevW = 0, prevRx = 0, prevRz = 0, prevA = 0;
                for (int s = 0; s <= armSegs; s++) {
                    float t = s / (float) armSegs;
                    float rad = R * (1.2f + 2.6f * t);
                    float th = spin * (1.5f - 0.7f * t) + arm * Mth.HALF_PI + t * 3.6f;
                    float cx = Mth.cos(th), sz = Mth.sin(th);
                    float px = cx * rad, pz = sz * rad;
                    float w = 0.20f * (R / 2.4f) * (1f - 0.8f * t) + 0.02f;
                    float a = (1f - t) * 0.85f * fade;
                    if (s > 0) {
                        float[] colA = t < 0.5f ? WHITE : CYAN;
                        set(0, prevX - prevRx * prevW, 0f, prevZ - prevRz * prevW, colA[0], colA[1], colA[2], prevA);
                        set(1, prevX + prevRx * prevW, 0f, prevZ + prevRz * prevW, colA[0], colA[1], colA[2], prevA);
                        set(2, px + cx * w, 0f, pz + sz * w, MAGENTA[0], MAGENTA[1], MAGENTA[2], a);
                        set(3, px - cx * w, 0f, pz - sz * w, MAGENTA[0], MAGENTA[1], MAGENTA[2], a);
                        flushPC(add, dm);
                    }
                    prevX = px; prevZ = pz; prevW = w; prevRx = cx; prevRz = sz; prevA = a;
                }
            }
            ps.popPose();
        }

        // 5. shockwaves: expanding at birth, contracting at collapse
        if (age < 16f) {
            float t = age / 16f;
            float rr = 1.5f + 15f * easeOutCubic(t);
            ringAxes(add, m, rgx, rgy, rgz, upx, upy, upz, rr - 0.15f, rr + 0.35f, 56, 0f,
                    WHITE, (1f - t) * 0.5f, GOLD, 0f);
            ringAxes(add, m, rgx, rgy, rgz, upx, upy, upz, rr - 1.2f, rr - 0.15f, 56, 0f,
                    GOLD, 0f, WHITE, (1f - t) * 0.8f);
        }
        if (age > 86f) {
            float t = clamp01((age - 86f) / 14f);
            float rr = 9f * (1f - t * t) + 0.5f;
            ringAxes(add, m, rgx, rgy, rgz, upx, upy, upz, rr - 0.1f, rr + 0.3f, 56, 0f,
                    MAGENTA, 0f, WHITE, t * 0.85f);
        }

        // 6. cracks in reality, drawn in the camera plane so they always face the viewer
        float grow = easeOutCubic(age / 12f);
        float reach = grow * 17f;
        float crackAlpha = fade * (0.85f + 0.15f * Mth.sin(age * 0.7f));
        float[][] cr = h.cracks;
        for (int i = 0; i < cr.length; i++) {
            float[] sg = cr[i];
            if (sg[4] >= reach) continue;
            float t = sg[5] > reach ? (reach - sg[4]) / (sg[5] - sg[4]) : 1f;
            float u0 = sg[0], v0 = sg[1];
            float u1 = u0 + (sg[2] - u0) * t, v1 = v0 + (sg[3] - v0) * t;
            float dx = u1 - u0, dy = v1 - v0;
            float len = Mth.sqrt(dx * dx + dy * dy);
            if (len < 1e-4f) continue;
            float nx = -dy / len, ny = dx / len;
            float flick = 0.75f + 0.25f * Mth.sin(age * 0.9f + i * 1.7f);
            // glow ribbon then white-hot core ribbon
            for (int pass = 0; pass < 2; pass++) {
                float w = sg[6] * (pass == 0 ? 3.4f : 1f);
                float[] col = pass == 0 ? PURPLE : WHITE;
                float a = crackAlpha * flick * (pass == 0 ? 0.40f : 1f);
                float ox = nx * w, oy = ny * w;
                set(0, rgx * (u0 - ox) + upx * (v0 - oy), rgy * (u0 - ox) + upy * (v0 - oy), rgz * (u0 - ox) + upz * (v0 - oy), col[0], col[1], col[2], a);
                set(1, rgx * (u0 + ox) + upx * (v0 + oy), rgy * (u0 + ox) + upy * (v0 + oy), rgz * (u0 + ox) + upz * (v0 + oy), col[0], col[1], col[2], a);
                set(2, rgx * (u1 + ox) + upx * (v1 + oy), rgy * (u1 + ox) + upy * (v1 + oy), rgz * (u1 + ox) + upz * (v1 + oy), col[0], col[1], col[2], a);
                set(3, rgx * (u1 - ox) + upx * (v1 - oy), rgy * (u1 - ox) + upy * (v1 - oy), rgz * (u1 - ox) + upz * (v1 - oy), col[0], col[1], col[2], a);
                flushPC(add, m);
            }
        }

        ps.popPose();
    }
}
