package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Allocation-free procedural geometry for the ascension and reality-break effects.
 * Everything scales with {@link #q} (0 = Low, 1 = Medium, 2 = High) so phones and desktops both stay smooth.
 */
public final class Fx {
    private Fx() {}

    public static final int FULL_BRIGHT = 15728880;

    /** Quality tier, refreshed every client tick from the config. */
    public static int q = 2;

    private static final float[] GOLD = {1.00f, 0.80f, 0.25f};
    private static final float[] WHITE = {1.00f, 1.00f, 1.00f};
    private static final float[] MAGENTA = {0.90f, 0.22f, 1.00f};
    private static final float[] CYAN = {0.25f, 0.85f, 1.00f};
    private static final float[] PURPLE = {0.55f, 0.15f, 0.95f};

    /** Squared cull distance, pulled in on phones (see Device.lodScale), refreshed once per tick. */
    public static float lod = 1f;

    private static float far2(float d) { d *= lod; return d * d; }

    private static int qi() { return q < 0 ? 0 : (q > 2 ? 2 : q); }

    private static final float[] SEGMUL = {0.45f, 0.7f, 1f};

    private static int seg(int base) { return Math.max(6, Math.round(base * SEGMUL[qi()])); }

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

    /**
     * The shared motion language: everything enters on an iOS-style spring (fast, a small overshoot, settles by
     * x = 1) and leaves with a short anticipation before it snaps away.
     */
    public static float spring(float x) {
        if (x <= 0f) return 0f;
        if (x >= 1f) return 1f;
        return 1f - (float) (Math.exp(-6.0 * x) * Math.cos(9.0 * x));
    }

    /** 0 -> 1, dipping slightly below 0 first (the inhale before a collapse). */
    public static float easeInBack(float x) {
        x = clamp01(x);
        float c1 = 1.70158f, c3 = c1 + 1f;
        return c3 * x * x * x - c1 * x * x;
    }

    public static float easeOutExpo(float x) { return x >= 1f ? 1f : (x <= 0f ? 0f : 1f - (float) Math.pow(2.0, -10.0 * x)); }

    public static float easeInCubic(float x) { x = clamp01(x); return x * x * x; }

    /** Deterministic pseudo-random in [-1, 1]. */
    private static float hash(int n) {
        n = (n << 13) ^ n;
        return 1f - ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7fffffff) / 1073741824f;
    }

    // ---------------------------------------------------------------- camera basis (set once per draw call)

    private static float rx, ry, rz, ux, uy, uz, lx, ly, lz;

    private static void camBasis(Camera cam) {
        Vector3f l = cam.getLeftVector(), u = cam.getUpVector(), lk = cam.getLookVector();
        rx = -l.x(); ry = -l.y(); rz = -l.z();
        ux = u.x(); uy = u.y(); uz = u.z();
        lx = lk.x(); ly = lk.y(); lz = lk.z();
    }

    // ---------------------------------------------------------------- quad emission

    private static final float[] Q = new float[28];

    private static void set(int i, float x, float y, float z, float r, float g, float b, float a) {
        int o = i * 7;
        Q[o] = x; Q[o + 1] = y; Q[o + 2] = z; Q[o + 3] = r; Q[o + 4] = g; Q[o + 5] = b; Q[o + 6] = a;
    }

    private static void set(int i, float x, float y, float z, float[] c, float a) {
        set(i, x, y, z, c[0], c[1], c[2], a);
    }

    private static void flushPC(VertexConsumer vc, Matrix4f m) {
        for (int k = 0; k < 4; k++) {
            int o = k * 7;
            vc.vertex(m, Q[o], Q[o + 1], Q[o + 2]).color(Q[o + 3], Q[o + 4], Q[o + 5], Q[o + 6]).endVertex();
        }
    }

    // ---------------------------------------------------------------- primitives

    private static final int[] ST = {6, 8, 12}, SL = {10, 14, 20};
    private static final float[][][][] SPH = new float[3][][][];

    static {
        for (int l = 0; l < 3; l++) {
            int st = ST[l], sl = SL[l];
            SPH[l] = new float[st + 1][sl + 1][3];
            for (int i = 0; i <= st; i++) {
                float phi = Mth.PI * i / st;
                for (int j = 0; j <= sl; j++) {
                    float th = Mth.TWO_PI * j / sl;
                    SPH[l][i][j][0] = Mth.sin(phi) * Mth.cos(th);
                    SPH[l][i][j][1] = Mth.cos(phi);
                    SPH[l][i][j][2] = Mth.sin(phi) * Mth.sin(th);
                }
            }
        }
    }

    private static void sphere(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz, float r,
                               float cr, float cg, float cb, float ca) {
        int l = qi();
        float[][][] s = SPH[l];
        for (int i = 0; i < ST[l]; i++) {
            for (int j = 0; j < SL[l]; j++) {
                float[] a = s[i][j], b = s[i][j + 1], c = s[i + 1][j + 1], d = s[i + 1][j];
                set(0, cx + a[0] * r, cy + a[1] * r, cz + a[2] * r, cr, cg, cb, ca);
                set(1, cx + b[0] * r, cy + b[1] * r, cz + b[2] * r, cr, cg, cb, ca);
                set(2, cx + c[0] * r, cy + c[1] * r, cz + c[2] * r, cr, cg, cb, ca);
                set(3, cx + d[0] * r, cy + d[1] * r, cz + d[2] * r, cr, cg, cb, ca);
                flushPC(vc, m);
            }
        }
    }

    /** Annulus in the plane spanned by axes A and B around (cx,cy,cz); colour/alpha gradient inner to outer. */
    private static void ringAxes(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz,
                                 float ax, float ay, float az, float bx, float by, float bz,
                                 float r0, float r1, int seg, float spin,
                                 float[] c0, float a0, float[] c1, float a1) {
        float step = Mth.TWO_PI / seg;
        float co0 = Mth.cos(spin), si0 = Mth.sin(spin);
        float x0 = ax * co0 + bx * si0, y0 = ay * co0 + by * si0, z0 = az * co0 + bz * si0;
        for (int i = 0; i < seg; i++) {
            float t1 = spin + (i + 1) * step;
            float co1 = Mth.cos(t1), si1 = Mth.sin(t1);
            float x1 = ax * co1 + bx * si1, y1 = ay * co1 + by * si1, z1 = az * co1 + bz * si1;
            set(0, cx + x0 * r0, cy + y0 * r0, cz + z0 * r0, c0, a0);
            set(1, cx + x0 * r1, cy + y0 * r1, cz + z0 * r1, c1, a1);
            set(2, cx + x1 * r1, cy + y1 * r1, cz + z1 * r1, c1, a1);
            set(3, cx + x1 * r0, cy + y1 * r0, cz + z1 * r0, c0, a0);
            flushPC(vc, m);
            x0 = x1; y0 = y1; z0 = z1;
        }
    }

    private static void ringAxes(VertexConsumer vc, Matrix4f m,
                                 float ax, float ay, float az, float bx, float by, float bz,
                                 float r0, float r1, int seg, float spin,
                                 float[] c0, float a0, float[] c1, float a1) {
        ringAxes(vc, m, 0f, 0f, 0f, ax, ay, az, bx, by, bz, r0, r1, seg, spin, c0, a0, c1, a1);
    }

    private static void column(VertexConsumer vc, Matrix4f m, float r, int seg, float y0, float y1,
                               float[] c, float a0, float a1) {
        for (int i = 0; i < seg; i++) {
            float t0 = i * Mth.TWO_PI / seg, t1 = (i + 1) * Mth.TWO_PI / seg;
            float x0 = Mth.cos(t0) * r, z0 = Mth.sin(t0) * r, x1 = Mth.cos(t1) * r, z1 = Mth.sin(t1) * r;
            set(0, x0, y0, z0, c, a0);
            set(1, x1, y0, z1, c, a0);
            set(2, x1, y1, z1, c, a1);
            set(3, x0, y1, z0, c, a1);
            flushPC(vc, m);
        }
    }

    /** Camera-facing ribbon between two points. */
    private static void ribbon(VertexConsumer vc, Matrix4f m,
                               float x0, float y0, float z0, float x1, float y1, float z1,
                               float w0, float w1, float[] c0, float a0, float[] c1, float a1) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float nx = dy * lz - dz * ly, ny = dz * lx - dx * lz, nz = dx * ly - dy * lx;
        float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-5f) return;
        nx /= len; ny /= len; nz /= len;
        set(0, x0 - nx * w0, y0 - ny * w0, z0 - nz * w0, c0, a0);
        set(1, x0 + nx * w0, y0 + ny * w0, z0 + nz * w0, c0, a0);
        set(2, x1 + nx * w1, y1 + ny * w1, z1 + nz * w1, c1, a1);
        set(3, x1 - nx * w1, y1 - ny * w1, z1 - nz * w1, c1, a1);
        flushPC(vc, m);
    }

    private static final float[] TMP = new float[3];

    /** Smooth rainbow, lightened towards white so it glows. */
    private static void hue(float h, float[] out) {
        out[0] = 0.62f + 0.38f * Mth.cos(Mth.TWO_PI * h);
        out[1] = 0.62f + 0.38f * Mth.cos(Mth.TWO_PI * (h + 0.3333f));
        out[2] = 0.62f + 0.38f * Mth.cos(Mth.TWO_PI * (h + 0.6667f));
    }

    private static final float[] HA = new float[3], HB = new float[3];

    /** Camera-plane ring whose colour cycles around the circumference. */
    private static void hueRing(VertexConsumer vc, Matrix4f m, float r0, float r1, int seg, float spin,
                                float hueShift, float aIn, float aOut) {
        for (int i = 0; i < seg; i++) {
            float t0 = spin + i * Mth.TWO_PI / seg, t1 = spin + (i + 1) * Mth.TWO_PI / seg;
            hue(hueShift + i / (float) seg, HA);
            hue(hueShift + (i + 1) / (float) seg, HB);
            float co0 = Mth.cos(t0), si0 = Mth.sin(t0), co1 = Mth.cos(t1), si1 = Mth.sin(t1);
            set(0, (rx * co0 + ux * si0) * r0, (ry * co0 + uy * si0) * r0, (rz * co0 + uz * si0) * r0, HA, aIn);
            set(1, (rx * co0 + ux * si0) * r1, (ry * co0 + uy * si0) * r1, (rz * co0 + uz * si0) * r1, HA, aOut);
            set(2, (rx * co1 + ux * si1) * r1, (ry * co1 + uy * si1) * r1, (rz * co1 + uz * si1) * r1, HB, aOut);
            set(3, (rx * co1 + ux * si1) * r0, (ry * co1 + uy * si1) * r0, (rz * co1 + uz * si1) * r0, HB, aIn);
            flushPC(vc, m);
        }
    }

    /** Ribbon lying on the ground (horizontal width), each end at its own height. */
    private static void groundRibbon(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0,
                                     float x1, float y1, float z1, float w,
                                     float r, float g, float b, float a) {
        float dx = x1 - x0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dz * dz);
        if (len < 1e-5f) return;
        float nx = -dz / len * w, nz = dx / len * w;
        set(0, x0 - nx, y0, z0 - nz, r, g, b, a);
        set(1, x0 + nx, y0, z0 + nz, r, g, b, a);
        set(2, x1 + nx, y1, z1 + nz, r, g, b, a);
        set(3, x1 - nx, y1, z1 - nz, r, g, b, a);
        flushPC(vc, m);
    }

    /** Ribbon lying flat in the XZ plane. */
    private static void flatLine(VertexConsumer vc, Matrix4f m, float x0, float z0, float x1, float z1,
                                 float y, float w, float[] col, float a) {
        float dx = x1 - x0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dz * dz);
        if (len < 1e-5f) return;
        float nx = -dz / len * w, nz = dx / len * w;
        set(0, x0 - nx, y, z0 - nz, col, a);
        set(1, x0 + nx, y, z0 + nz, col, a);
        set(2, x1 + nx, y, z1 + nz, col, a);
        set(3, x1 - nx, y, z1 - nz, col, a);
        flushPC(vc, m);
    }

    /** Jagged, flickering lightning bolt (glow ribbon + white core). */
    private static void bolt(VertexConsumer vc, Matrix4f m,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             int segs, float amp, int seed, float width, float[] col, float a) {
        float px = x0, py = y0, pz = z0;
        for (int i = 1; i <= segs; i++) {
            float t = i / (float) segs;
            float nx = x0 + (x1 - x0) * t, ny = y0 + (y1 - y0) * t, nz = z0 + (z1 - z0) * t;
            if (i < segs) {
                float o = amp * Mth.sin(t * Mth.PI);
                float h1 = hash(seed * 31 + i * 7), h2 = hash(seed * 17 + i * 13 + 5);
                nx += (rx * h1 + ux * h2) * o;
                ny += (ry * h1 + uy * h2) * o;
                nz += (rz * h1 + uz * h2) * o;
            }
            ribbon(vc, m, px, py, pz, nx, ny, nz, width * 3f, width * 3f, col, a * 0.4f, col, a * 0.4f);
            ribbon(vc, m, px, py, pz, nx, ny, nz, width, width, WHITE, a, WHITE, a);
            px = nx; py = ny; pz = nz;
        }
    }

    /** Rays radiating in the camera plane around a point. */
    private static void sunburst(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz,
                                 int n, float r0, float len, float spin, float[] col, float a) {
        for (int i = 0; i < n; i++) {
            float ang = spin + i * Mth.TWO_PI / n;
            float L = len * (0.55f + 0.45f * Math.abs(hash(i * 5 + 1)));
            float half = (Mth.TWO_PI / n) * 0.22f * (0.6f + 0.4f * Math.abs(hash(i * 3 + 2)));
            float c0 = Mth.cos(ang - half), s0 = Mth.sin(ang - half);
            float c1 = Mth.cos(ang + half), s1 = Mth.sin(ang + half);
            float cm = Mth.cos(ang), sm = Mth.sin(ang);
            set(0, cx + (rx * c0 + ux * s0) * r0, cy + (ry * c0 + uy * s0) * r0, cz + (rz * c0 + uz * s0) * r0, col, a);
            set(1, cx + (rx * c1 + ux * s1) * r0, cy + (ry * c1 + uy * s1) * r0, cz + (rz * c1 + uz * s1) * r0, col, a);
            set(2, cx + (rx * cm + ux * sm) * L, cy + (ry * cm + uy * sm) * L, cz + (rz * cm + uz * sm) * L, col, 0f);
            set(3, cx + (rx * cm + ux * sm) * L, cy + (ry * cm + uy * sm) * L, cz + (rz * cm + uz * sm) * L, col, 0f);
            flushPC(vc, m);
        }
    }

    /** Glass shard: white tip, magenta edges, fading tail. f is the long axis (not necessarily unit). */
    private static void kite(VertexConsumer vc, Matrix4f m, float x, float y, float z,
                             float fx, float fy, float fz, float s, float a) {
        float sx = fy * lz - fz * ly, sy = fz * lx - fx * lz, sz = fx * ly - fy * lx;
        float l = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (l < 1e-5f) return;
        float wd = s * 0.38f / l;
        sx *= wd; sy *= wd; sz *= wd;
        set(0, x + fx * s, y + fy * s, z + fz * s, 1f, 1f, 1f, a);
        set(1, x + sx, y + sy, z + sz, MAGENTA, a * 0.8f);
        set(2, x - fx * s * 0.6f, y - fy * s * 0.6f, z - fz * s * 0.6f, PURPLE, a * 0.25f);
        set(3, x - sx, y - sy, z - sz, MAGENTA, a * 0.8f);
        flushPC(vc, m);
    }

    // ---------------------------------------------------------------- halo (player-space)

    public static void halo(PoseStack ps, VertexConsumer vc, float y, float scale, float age, float alpha) {
        if (scale < 0.01f || alpha < 0.01f) return;
        ps.pushPose();
        ps.translate(0f, y, 0f);
        ps.mulPose(Axis.XP.rotationDegrees(7f));
        ps.mulPose(Axis.YP.rotationDegrees(age * 3f - 40f * (1f - easeOutCubic(age / 30f))));
        ps.mulPose(Axis.XP.rotationDegrees(2.5f * Mth.sin(age * 0.11f)));
        ps.scale(scale, scale, scale);
        Matrix4f m = ps.last().pose();

        float shimmer = 0.9f + 0.1f * Mth.sin(age * 0.35f);
        float a = alpha * shimmer;
        float R = 0.46f, r = 0.34f, h = 0.035f;
        int seg = seg(28);
        boolean soft = qi() > 0;
        for (int i = 0; i < seg; i++) {
            float t0 = i * Mth.TWO_PI / seg, t1 = (i + 1) * Mth.TWO_PI / seg;
            float c0 = Mth.cos(t0), s0 = Mth.sin(t0), c1 = Mth.cos(t1), s1 = Mth.sin(t1);
            for (int face = 0; face < 2; face++) {
                float yy = face == 0 ? h : -h;
                set(0, c0 * r, yy, s0 * r, 1f, 0.95f, 0.7f, a);
                set(1, c0 * R, yy, s0 * R, GOLD, a);
                set(2, c1 * R, yy, s1 * R, GOLD, a);
                set(3, c1 * r, yy, s1 * r, 1f, 0.95f, 0.7f, a);
                flushPC(vc, m);
            }
            set(0, c0 * R, -h, s0 * R, GOLD, a);
            set(1, c1 * R, -h, s1 * R, GOLD, a);
            set(2, c1 * R, h, s1 * R, GOLD, a);
            set(3, c0 * R, h, s0 * R, GOLD, a);
            flushPC(vc, m);
            if (soft) {
                set(0, c0 * R, 0f, s0 * R, GOLD, a * 0.30f);
                set(1, c0 * (R + 0.22f), 0f, s0 * (R + 0.22f), GOLD, 0f);
                set(2, c1 * (R + 0.22f), 0f, s1 * (R + 0.22f), GOLD, 0f);
                set(3, c1 * R, 0f, s1 * R, GOLD, a * 0.30f);
                flushPC(vc, m);
                set(0, c0 * r, 0f, s0 * r, GOLD, a * 0.30f);
                set(1, c0 * (r - 0.14f), 0f, s0 * (r - 0.14f), GOLD, 0f);
                set(2, c1 * (r - 0.14f), 0f, s1 * (r - 0.14f), GOLD, 0f);
                set(3, c1 * r, 0f, s1 * r, GOLD, a * 0.30f);
                flushPC(vc, m);
            }
        }
        ps.popPose();
    }

    // ---------------------------------------------------------------- "Let there be light"

    public static void drawAscension(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam,
                                     double px, double py, double pz, double groundY, float age, int duration,
                                     float bodyYaw) {
        float fadeIn = Math.min(1f, spring(age / 16f));
        float fadeOut = 1f - easeInCubic((age - (duration - 14f)) / 14f);
        float alpha = fadeIn * fadeOut;
        if (alpha < 0.01f) return;

        camBasis(cam);
        Vec3 c = cam.getPosition();
        int ql = qi();
        VertexConsumer vc = buf.getBuffer(FxRenderTypes.GLOW);

        ps.pushPose();
        ps.translate(px - c.x, -c.y, pz - c.z);
        Matrix4f m = ps.last().pose();

        float gy = (float) groundY;
        float yp = (float) py;
        float yb = gy - 0.5f, yt = yp + 60f;
        float pulse = 1f + 0.10f * Mth.sin(age * 0.45f);

        // --- pillar: haze, beam, hot core
        if (ql > 0) {
            column(vc, m, 1.05f * pulse, seg(20), yb, yp, GOLD, 0.05f * alpha, 0.22f * alpha);
            column(vc, m, 1.05f * pulse, seg(20), yp, yt, GOLD, 0.22f * alpha, 0f);
        }
        column(vc, m, 0.62f * pulse, seg(20), yb, yp, GOLD, 0.10f * alpha, 0.50f * alpha);
        column(vc, m, 0.62f * pulse, seg(20), yp, yt, GOLD, 0.50f * alpha, 0f);
        column(vc, m, 0.26f, seg(16), yb, yp, WHITE, 0.2f * alpha, 0.9f * alpha);
        column(vc, m, 0.26f, seg(16), yp, yt, WHITE, 0.9f * alpha, 0f);

        // --- rings of light climbing the beam
        int nr = ql == 0 ? 2 : (ql == 1 ? 4 : 6);
        float span = Math.max(8f, (yp - gy) + 14f);
        for (int i = 0; i < nr; i++) {
            float f = ((age * 0.55f + i * span / nr) % span) / span;
            float y = gy + f * span;
            float ra = alpha * Mth.sin(f * Mth.PI);
            ringAxes(vc, m, 0f, y, 0f, 1, 0, 0, 0, 0, 1, 1.55f, 1.95f, seg(28),
                    age * 0.05f * ((i & 1) == 0 ? 1f : -1f), WHITE, ra * 0.9f, GOLD, 0f);
        }

        // --- golden helices wrapping the beam
        int strands = ql == 0 ? 0 : (ql == 1 ? 2 : 3);
        int pts = ql == 1 ? 18 : 30;
        float y0 = gy, y1 = yp + 8f;
        for (int s = 0; s < strands; s++) {
            float ppx = 0, ppy = 0, ppz = 0;
            for (int k = 0; k <= pts; k++) {
                float y = y0 + (y1 - y0) * k / pts;
                float ang = y * 0.55f + age * 0.16f + s * Mth.TWO_PI / strands;
                float rad = 1.5f + 0.25f * Mth.sin(y * 0.3f + age * 0.1f);
                float x = Mth.cos(ang) * rad, z = Mth.sin(ang) * rad;
                if (k > 0) {
                    float ta = alpha * 0.75f * Mth.sin(Mth.PI * k / pts);
                    ribbon(vc, m, ppx, ppy, ppz, x, y, z, 0.07f, 0.07f, GOLD, ta, WHITE, ta);
                }
                ppx = x; ppy = y; ppz = z;
            }
        }

        // --- wings of light unfurling from the shoulders
        if (age > 14f && ql > 0) {
            float unfurl = easeOutBack((age - 14f) / 26f);
            float wa = alpha * clamp01((age - 14f) / 10f);
            float yr = bodyYaw * Mth.DEG_TO_RAD;
            float rgx = -Mth.cos(yr), rgz = -Mth.sin(yr);
            float bkx = Mth.sin(yr), bkz = -Mth.cos(yr);
            int feathers = ql == 1 ? 6 : 9;
            float sy2 = yp + 1.3f;
            for (int side = -1; side <= 1; side += 2) {
                float sx0 = side * rgx * 0.22f, sz0 = side * rgz * 0.22f;
                for (int k = 0; k < feathers; k++) {
                    float f = k / (float) (feathers - 1);
                    float flap = 0.12f * Mth.sin(age * 0.09f + f * 0.6f);
                    float phi = (Mth.lerp(f, -0.15f, 1.25f) + flap) * unfurl;
                    float cp = Mth.cos(phi), sp = Mth.sin(phi);
                    float dxw = side * rgx * cp + bkx * 0.45f, dyw = sp, dzw = side * rgz * cp + bkz * 0.45f;
                    float dl = Mth.sqrt(dxw * dxw + dyw * dyw + dzw * dzw) + 1e-4f;
                    dxw /= dl; dyw /= dl; dzw /= dl;
                    float L = (1.4f + 2.0f * Math.max(0f, 1f - Math.abs(f - 0.45f) * 1.2f)) * unfurl;
                    float mx = sx0 + dxw * L * 0.6f, my = sy2 + dyw * L * 0.6f, mz = sz0 + dzw * L * 0.6f;
                    float ex = sx0 + dxw * L, ey = sy2 + dyw * L, ez = sz0 + dzw * L;
                    ribbon(vc, m, sx0, sy2, sz0, mx, my, mz, 0.05f, 0.17f, WHITE, wa * 0.9f, WHITE, wa * 0.85f);
                    ribbon(vc, m, mx, my, mz, ex, ey, ez, 0.17f, 0f, WHITE, wa * 0.85f, GOLD, wa * 0.3f);
                    if (ql > 1) {
                        ribbon(vc, m, sx0, sy2, sz0, ex, ey, ez, 0.34f, 0.04f, GOLD, wa * 0.18f, GOLD, 0f);
                    }
                }
            }
        }

        // --- sunburst behind the player
        if (age > 12f) {
            float grow = easeOutCubic((age - 12f) / 40f);
            int rays = ql == 0 ? 10 : (ql == 1 ? 16 : 24);
            sunburst(vc, m, lx * 1.6f, yp + 1.0f + ly * 1.6f, lz * 1.6f, rays, 0.9f, 3f + 9f * grow,
                    age * 0.012f, GOLD, 0.34f * alpha);
        }

        // --- ground sigil
        float sa = alpha * (1f - 0.65f * smooth((age - 25f) / 120f));
        float sy = gy + 0.06f, spin = age * 0.02f;
        if (ql > 0) {
            ringAxes(vc, m, 0f, sy, 0f, 1, 0, 0, 0, 0, 1, 0f, 5.2f, seg(32), 0f, GOLD, 0.20f * sa, GOLD, 0.02f * sa);
        }
        ringAxes(vc, m, 0f, sy, 0f, 1, 0, 0, 0, 0, 1, 5.15f, 5.4f, seg(48), 0f, WHITE, 0.9f * sa, GOLD, 0.5f * sa);
        ringAxes(vc, m, 0f, sy, 0f, 1, 0, 0, 0, 0, 1, 3.4f, 3.52f, seg(40), 0f, GOLD, 0.8f * sa, GOLD, 0.8f * sa);
        if (ql > 0) {
            for (int tri = 0; tri < 2; tri++) {
                for (int k = 0; k < 3; k++) {
                    float a0 = spin + (tri * 3 + k * 2) * Mth.PI / 3f;
                    float a1 = spin + (tri * 3 + (k + 1) * 2) * Mth.PI / 3f;
                    flatLine(vc, m, Mth.cos(a0) * 5.15f, Mth.sin(a0) * 5.15f, Mth.cos(a1) * 5.15f, Mth.sin(a1) * 5.15f,
                            sy, 0.07f, GOLD, 0.85f * sa);
                }
            }
        }
        if (ql > 1) {
            for (int k = 0; k < 24; k++) {
                float a0 = -spin * 2f + k * Mth.TWO_PI / 24f;
                float cc = Mth.cos(a0), ss = Mth.sin(a0);
                flatLine(vc, m, cc * 5.5f, ss * 5.5f, cc * (k % 2 == 0 ? 6.3f : 5.9f), ss * (k % 2 == 0 ? 6.3f : 5.9f),
                        sy, 0.05f, WHITE, 0.6f * sa);
            }
        }

        // --- ground shockwave at the start
        if (age < 26f) {
            float t = age / 26f;
            float rr = 1f + 12f * easeOutCubic(t);
            ringAxes(vc, m, 0f, gy + 0.08f, 0f, 1, 0, 0, 0, 0, 1, rr - 0.5f, rr + 0.25f, seg(48), 0f,
                    GOLD, 0f, WHITE, (1f - t) * 0.9f);
            if (ql > 0) {
                ringAxes(vc, m, 0f, gy + 0.08f, 0f, 1, 0, 0, 0, 0, 1, rr - 1.6f, rr - 0.5f, seg(48), 0f,
                        GOLD, 0f, GOLD, (1f - t) * 0.35f);
            }
        }

        // --- climax: a wave of light expanding from the player
        float ct = (age - (duration - 32f)) / 24f;
        if (ct > 0f && ct < 1f) {
            float rr = 1f + 55f * easeOutCubic(ct);
            float ca = (1f - ct) * (1f - ct);
            sphere(vc, m, 0f, yp + 1f, 0f, rr, 1f, 1f, 1f, 0.30f * ca);
            if (ql > 0) sphere(vc, m, 0f, yp + 1f, 0f, rr * 1.04f, GOLD[0], GOLD[1], GOLD[2], 0.22f * ca);
        }

        ps.popPose();
    }

    // ---------------------------------------------------------------- reality hole

    // ---------------------------------------------------------------- quasars

    private static final float[] Q_HOT = {1.00f, 0.97f, 0.90f}, Q_YEL = {1.00f, 0.80f, 0.42f}, Q_ORA = {1.00f, 0.47f, 0.13f},
            Q_RED = {0.60f, 0.09f, 0.04f}, Q_JET = {0.50f, 0.72f, 1.00f}, Q_JETC = {0.86f, 0.94f, 1.00f};
    private static final float[] QC0 = new float[3], QC1 = new float[3];

    /** Disc colour by radius (u: 0 inner edge .. 1 outer): white-hot, yellow, orange, deep red; then Doppler-shifted. */
    private static void discColor(float u, float dop, float[] out) {
        float[] a, b;
        float t;
        if (u < 0.22f) { a = Q_HOT; b = Q_YEL; t = u / 0.22f; }
        else if (u < 0.58f) { a = Q_YEL; b = Q_ORA; t = (u - 0.22f) / 0.36f; }
        else { a = Q_ORA; b = Q_RED; t = (u - 0.58f) / 0.42f; }
        for (int i = 0; i < 3; i++) out[i] = a[i] + (b[i] - a[i]) * t;
        // the side swinging towards you is brighter and whiter, the side swinging away dimmer and redder
        if (dop > 0f) { for (int i = 0; i < 3; i++) out[i] += (1f - out[i]) * 0.55f * dop; }
        else { out[1] *= 1f + 0.55f * dop; out[2] *= 1f + 0.85f * dop; }
    }

    /**
     * The disc's far side as gravity bends it round the hole: a ring hugging the horizon, swelling into arcs over the
     * top and under the bottom as the disc turns edge-on, its colour running from white-hot inside to orange out,
     * Doppler-brightened on the side whose matter is coming at you.
     */
    private static void lensArcs(VertexConsumer add, Matrix4f m, float R, float fade,
                                 float bxx, float bxy, float bxz, float byx, float byy, float byz,
                                 float bzx, float bzy, float bzz, float age) {
        // the disc's normal, seen in the camera's plane
        float nr = byx * rx + byy * ry + byz * rz, nu = byx * ux + byy * uy + byz * uz;
        float nl = Mth.sqrt(nr * nr + nu * nu);
        float edge = clamp01(1f - Math.abs(byx * lx + byy * ly + byz * lz));
        if (nl > 1.0E-3f) { nr /= nl; nu /= nl; } else { nr = 0f; nu = 1f; edge = 0f; }
        int n = seg(72);
        float prevX = 0f, prevY = 0f, prevZ = 0f, pw = 0f, pdop = 0f;
        for (int i = 0; i <= n; i++) {
            float th = i * Mth.TWO_PI / n;
            float co = Mth.cos(th), si = Mth.sin(th);
            float dx = rx * co + ux * si, dy = ry * co + uy * si, dz = rz * co + uz * si;
            float over = Math.abs(co * nr + si * nu);
            float w = 0.35f + 0.65f * (edge * over * over + (1f - edge) * 0.55f);
            w *= 0.9f + 0.1f * Mth.sin(th * 6f + age * 0.08f);
            // Doppler from the disc point this way lies: its orbit's velocity against your line of sight
            float pc = dx * bxx + dy * bxy + dz * bxz, ps = dx * bzx + dy * bzy + dz * bzz;
            float pl = Mth.sqrt(pc * pc + ps * ps) + 1.0E-5f;
            pc /= pl; ps /= pl;
            float tvx = -bxx * ps + bzx * pc, tvy = -bxy * ps + bzy * pc, tvz = -bxz * ps + bzz * pc;
            float dop = Mth.clamp(-(tvx * lx + tvy * ly + tvz * lz) * 0.9f, -0.85f, 0.85f);
            if (i > 0) {
                float ri = R * 1.03f;
                float roP = R * (1.35f + 0.75f * pw), roC = R * (1.35f + 0.75f * w);
                discColor(0.05f, pdop, QC0); discColor(0.55f, pdop, QC1);
                float bp = 1f + 0.5f * Math.max(0f, pdop), bc = 1f + 0.5f * Math.max(0f, dop);
                set(0, prevX * ri, prevY * ri, prevZ * ri, QC0, Math.min(1f, 0.95f * pw * bp * fade));
                set(1, prevX * roP, prevY * roP, prevZ * roP, QC1, 0f);
                discColor(0.55f, dop, QC1);
                set(2, dx * roC, dy * roC, dz * roC, QC1, 0f);
                discColor(0.05f, dop, QC0);
                set(3, dx * ri, dy * ri, dz * ri, QC0, Math.min(1f, 0.95f * w * bc * fade));
                flushPC(add, m);
            }
            prevX = dx; prevY = dy; prevZ = dz; pw = w; pdop = dop;
        }
    }

    /** Thin streams of matter wound from the disc's rim down onto the horizon, turning with the disc. */
    private static void infall(VertexConsumer add, Matrix4f m, float R, float rin, float rout, float fade,
                               float bxx, float bxy, float bxz, float bzx, float bzy, float bzz, float age, int streams) {
        int steps = 18;
        float r1 = R * 1.02f;
        for (int k = 0; k < streams; k++) {
            float phase = k * Mth.TWO_PI / streams + hash(k * 31 + 7) * 0.8f;
            float px = 0f, py = 0f, pz = 0f, pa = 0f, pu = 0f;
            for (int i = 0; i <= steps; i++) {
                float t = i / (float) steps;
                float r = rout * 0.92f * (float) Math.pow(r1 / (rout * 0.92f), t);
                // inner matter turns faster (Kepler), so each stream winds as it falls
                float ang = phase + t * Mth.PI * 2.6f + age * 0.5f / (float) Math.pow(r / Math.max(0.05f, R), 1.5);
                float co = Mth.cos(ang), si = Mth.sin(ang);
                float x = (bxx * co + bzx * si) * r, y = (bxy * co + bzy * si) * r, z = (bxz * co + bzz * si) * r;
                float u = clamp01((r - rin) / Math.max(1.0E-3f, rout - rin));
                float a = Mth.sin(t * Mth.PI) * 0.55f * fade;
                if (i > 0) {
                    discColor(pu, 0f, QC0); discColor(u, 0f, QC1);
                    ribbon(add, m, px, py, pz, x, y, z, R * 0.05f, R * 0.035f, QC0, pa, QC1, a);
                }
                px = x; py = y; pz = z; pa = a; pu = u;
            }
        }
    }

    /** Two strands twisting round a jet (side sd), the helix widening as the beam goes out. */
    private static void helix(VertexConsumer add, Matrix4f m, float R, float jr0, float jl, int sd,
                              float byx, float byy, float byz, float bxx, float bxy, float bxz,
                              float bzx, float bzy, float bzz, float age, float fade, int steps) {
        // at least eight points a turn, or it reads as a zig-zag
        float turns = Math.min(Math.max(2f, jl / (R * 5f)), steps / 8f);
        for (int strand = 0; strand < 2; strand++) {
            float px = 0f, py = 0f, pz = 0f, pa = 0f;
            for (int i = 0; i <= steps; i++) {
                float t = i / (float) steps;
                float along = jr0 + jl * t;
                float rad = R * (0.3f + 0.9f * t);
                float ang = t * turns * Mth.TWO_PI * sd - age * 0.35f + strand * Mth.PI;
                float co = Mth.cos(ang), si = Mth.sin(ang);
                float x = byx * sd * along + (bxx * co + bzx * si) * rad;
                float y = byy * sd * along + (bxy * co + bzy * si) * rad;
                float z = byz * sd * along + (bxz * co + bzz * si) * rad;
                float a = (1f - t) * 0.6f * fade;
                if (i > 0) ribbon(add, m, px, py, pz, x, y, z, R * 0.07f, R * 0.07f, Q_JETC, pa, Q_JET, a);
                px = x; py = y; pz = z; pa = a;
            }
        }
    }

    /**
     * A rift / black hole drawn as a quasar: a black event horizon; a thin white photon ring; a warm halo hugging the
     * horizon (the far side of the disc, bent round the hole); a flat accretion disc running from white-hot at its
     * inner edge to deep red at its rim, with orbiting streaks (inner ones faster) and Doppler beaming (the side
     * coming at you brighter and whiter) and wound into spiral arms; streams of matter spiralling in; the disc's far
     * side bent over the top and under the bottom of the hole; and two narrow blue-white jets out of the poles,
     * strands twisting round them and knots racing along them. Built to keep overdraw low: few layers, nothing much
     * wider than the disc.
     */
    public static void drawHole(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam,
                                ClientState.Hole h, float age, Vec3 puncher) {
        // Timings below are written for a 100-tick rift; lesser rifts play the same animation faster.
        age = age * 100f / h.life;
        if (age < 0f || age > 102f) return;

        Vec3 c = cam.getPosition();
        float hx = (float) (h.x - c.x), hy = (float) (h.y - c.y), hz = (float) (h.z - c.z);
        float dist2 = hx * hx + hy * hy + hz * hz;
        // the jets reach far past the hole, so it stays drawn from much further away
        if (dist2 > far2(Math.min(1200f, 220f * Math.max(1f, h.scale)))) return;
        camBasis(cam);
        if (behind(hx, hy, hz, Math.min(700f, 100f * h.scale))) return;
        int ql = qi();

        final float rmax = 2.4f;
        float appear = spring(age / 14f);
        // the hole inhales (swells a touch) and then snaps shut
        float collapse = easeInBack((age - 86f) / 14f);
        float R = rmax * appear * (1f - collapse);
        float fade = 1f - smooth((age - 80f) / 20f);
        float intro = clamp01(age / 6f);
        if (R < 0.02f && age > 50f) return;

        VertexConsumer core = buf.getBuffer(FxRenderTypes.CORE);
        VertexConsumer add = buf.getBuffer(FxRenderTypes.GLOW);
        ps.pushPose();
        ps.translate(hx, hy, hz);
        float sc = h.scale;
        if (sc != 1f) ps.scale(sc, sc, sc);
        Matrix4f m = ps.last().pose();

        // disc plane (X, Z) and spin axis (Y), in world directions
        float bxx, bxy, bxz, byx, byy, byz, bzx, bzy, bzz;
        if (h.cutAxes != null) {
            float[] k = h.cutAxes;
            bxx = k[0]; bxy = k[1]; bxz = k[2]; bzx = k[3]; bzy = k[4]; bzz = k[5];
            byx = k[1] * k[5] - k[2] * k[4]; byy = k[2] * k[3] - k[0] * k[5]; byz = k[0] * k[4] - k[1] * k[3];
            float n = Mth.sqrt(byx * byx + byy * byy + byz * byz) + 1e-6f;
            byx /= n; byy /= n; byz /= n;
        } else {
            // a fixed, slightly tilted disc: Rx(62) * Rz(18)
            bxx = 0.951f; bxy = 0.1451f; bxz = 0.2728f;
            byx = -0.309f; byy = 0.4465f; byz = 0.8397f;
            bzx = 0f; bzy = -0.8829f; bzz = 0.4695f;
        }

        // 1. the event horizon (not while the camera is inside it: someone being pulled in would see only black)
        float horizon = R * sc * 1.08f;
        if (R > 0.02f && dist2 > horizon * horizon) sphere(core, m, 0f, 0f, 0f, R, 0f, 0f, 0f, 1f);

        if (R > 0.05f) {
            // 2. soft warm bloom, pushed behind the hole
            if (ql > 0) ringAxes(add, m, lx * R * 0.6f, ly * R * 0.6f, lz * R * 0.6f, rx, ry, rz, ux, uy, uz,
                    R * 1.05f, R * 4.0f, seg(40), 0f, Q_ORA, 0.26f * fade * intro, Q_RED, 0f);
            // 3. the far side of the disc, lensed round the horizon: bright arcs over the top and under the bottom
            //    (strongest when you see the disc edge-on), the side coming at you brighter
            lensArcs(add, m, R, fade, bxx, bxy, bxz, byx, byy, byz, bzx, bzy, bzz, age);
            // 4. photon ring: a thin white circle, and a fainter second image just inside the first arcs
            ringAxes(add, m, rx, ry, rz, ux, uy, uz, R * 0.99f, R * 1.05f, seg(72), 0f, WHITE, fade, WHITE, 0.6f * fade);
            if (ql > 0) ringAxes(add, m, rx, ry, rz, ux, uy, uz, R * 1.1f, R * 1.13f, seg(72), 0f, Q_HOT, 0.45f * fade, Q_HOT, 0.2f * fade);

            // 5. the accretion disc
            int nseg = seg(ql == 2 ? 96 : 64), bands = ql == 0 ? 3 : (ql == 1 ? 6 : 10);
            float rin = R * 1.3f, rout = R * 4.3f;
            for (int bnd = 0; bnd < bands; bnd++) {
                float u0 = bnd / (float) bands, u1 = (bnd + 1) / (float) bands;
                float r0 = rin + (rout - rin) * u0, r1 = rin + (rout - rin) * u1;
                float mid = (r0 + r1) * 0.5f / Math.max(0.05f, R);
                // Kepler: inner rings turn faster
                float omega = 0.6f / (float) Math.pow(mid, 1.5);
                float bright = (0.78f + 0.22f * Mth.sin(bnd * 2.3f + age * 0.04f)) * fade;
                float a0 = bright * (float) Math.pow(1f - u0, 0.7f), a1 = bright * (float) Math.pow(1f - u1, 0.7f);
                float pc = 1f, ps0 = 0f, pdop = 0f, pstr = 0f;
                for (int i = 0; i <= nseg; i++) {
                    float th = i * Mth.TWO_PI / nseg;
                    float co = Mth.cos(th), si = Mth.sin(th);
                    // orbital velocity direction at this point, against the view direction: Doppler beaming
                    float tvx = -bxx * si + bzx * co, tvy = -bxy * si + bzy * co, tvz = -bxz * si + bzz * co;
                    float dop = Mth.clamp(-(tvx * lx + tvy * ly + tvz * lz) * 0.9f, -0.85f, 0.85f);
                    // spiral arms wound by the shear (the phase runs with log radius), and finer turbulence
                    float lr = (float) Math.log(mid);
                    float streak = 0.74f + 0.16f * Mth.sin(th * 3f - lr * 7f - age * omega + bnd * 0.4f)
                            + 0.1f * Mth.sin(th * 11f + lr * 13f - age * omega * 1.7f + bnd * 2.1f);
                    if (i > 0) {
                        float dx0 = bxx * pc + bzx * ps0, dy0 = bxy * pc + bzy * ps0, dz0 = bxz * pc + bzz * ps0;
                        float dx1 = bxx * co + bzx * si, dy1 = bxy * co + bzy * si, dz1 = bxz * co + bzz * si;
                        discColor(u0, pdop, QC0); discColor(u1, pdop, QC1);
                        float bp = 1f + 0.6f * Math.max(0f, pdop), b1 = 1f + 0.6f * Math.max(0f, dop);
                        set(0, dx0 * r0, dy0 * r0, dz0 * r0, QC0, Math.min(1f, a0 * pstr * bp));
                        set(1, dx0 * r1, dy0 * r1, dz0 * r1, QC1, Math.min(1f, a1 * pstr * bp));
                        discColor(u1, dop, QC1);
                        set(2, dx1 * r1, dy1 * r1, dz1 * r1, QC1, Math.min(1f, a1 * streak * b1));
                        discColor(u0, dop, QC0);
                        set(3, dx1 * r0, dy1 * r0, dz1 * r0, QC0, Math.min(1f, a0 * streak * b1));
                        flushPC(add, m);
                    }
                    pc = co; ps0 = si; pdop = dop; pstr = streak;
                }
            }
            // the white-hot inner edge of the disc
            ringAxes(add, m, bxx, bxy, bxz, bzx, bzy, bzz, R * 1.22f, R * 1.4f, seg(56), 0f, WHITE, 0.9f * fade, Q_HOT, 0.4f * fade);

            // 5b. matter spiralling in: thin streams wound from the rim down onto the horizon
            if (ql > 0) infall(add, m, R, rin, rout, fade, bxx, bxy, bxz, bzx, bzy, bzz, age, ql == 1 ? 3 : 5);

            // 6. hot sparks orbiting in the disc
            if (ql > 0) {
                int sparks = ql == 1 ? 14 : 30;
                for (int i = 0; i < sparks; i++) {
                    float ph = hash(i * 9 + 4) * 0.5f + 0.5f;
                    float rr = rin + (rout - rin) * ph * 0.9f;
                    float ang = age * 0.6f / (float) Math.pow(rr / Math.max(0.05f, R), 1.5) + i * 2.4f;
                    float ex = (bxx * Mth.cos(ang) + bzx * Mth.sin(ang)) * rr, ey = (bxy * Mth.cos(ang) + bzy * Mth.sin(ang)) * rr,
                            ez = (bxz * Mth.cos(ang) + bzz * Mth.sin(ang)) * rr;
                    discColor(ph * 0.8f, 0f, QC0);
                    ringAxes(add, m, ex, ey, ez, rx, ry, rz, ux, uy, uz, 0f, R * 0.06f + 0.05f, 6, 0f, QC0, 0.9f * fade, QC0, 0f);
                }
            }

            // 7. the jets: narrow blue-white beams out of both poles, with knots racing along them
            float launch = easeOutExpo((age - 3f) / 14f);
            float jetMax = Math.min(rmax * (h.giant ? 40f : h.lesser ? 18f : 28f), 700f / sc);
            float jl = jetMax * launch * (1f - Math.max(0f, collapse));
            if (jl > 0.1f) {
                float flick = 0.88f + 0.12f * Mth.sin(age * 1.7f);
                float jr0 = R * 1.02f;
                int knots = ql == 0 ? 2 : (ql == 1 ? 4 : 6);
                for (int sd = -1; sd <= 1; sd += 2) {
                    float dxj = byx * sd, dyj = byy * sd, dzj = byz * sd;
                    float bx = dxj * jr0, by = dyj * jr0, bz = dzj * jr0;
                    float ex = dxj * (jr0 + jl), ey = dyj * (jr0 + jl), ez = dzj * (jr0 + jl);
                    if (ql > 0) ribbon(add, m, bx, by, bz, ex, ey, ez, R * 0.5f, R * 1.3f, Q_JET, 0.28f * fade * flick, Q_JET, 0f);
                    ribbon(add, m, bx, by, bz, ex, ey, ez, R * 0.2f, R * 0.32f, Q_JETC, fade, Q_JET, 0.08f * fade);
                    ribbon(add, m, bx, by, bz, ex, ey, ez, R * 0.07f, R * 0.1f, WHITE, fade, WHITE, 0.3f * fade);
                    // two strands twisting round the beam, widening as it goes
                    if (ql > 0) helix(add, m, R, jr0, jl, sd, byx, byy, byz, bxx, bxy, bxz, bzx, bzy, bzz, age, fade, ql == 1 ? 14 : 28);
                    for (int kk = 0; kk < knots; kk++) {
                        float kf = (age * 0.035f + kk / (float) knots + 0.1f * hash(kk * 13 + sd)) % 1f;
                        float along = jr0 + jl * kf;
                        ringAxes(add, m, dxj * along, dyj * along, dzj * along, rx, ry, rz, ux, uy, uz,
                                0f, R * (0.22f + 0.3f * kf), 8, 0f, WHITE, (1f - kf) * 0.9f * fade, Q_JET, 0f);
                    }
                    if (ql > 0) ringAxes(add, m, ex, ey, ez, rx, ry, rz, ux, uy, uz, 0f, R * (1.0f + 0.8f * launch), seg(16), 0f,
                            Q_JET, 0.3f * fade * launch, Q_JET, 0f);
                }
            }
        }

        // 8. a ring of light at birth, and the last breath at collapse
        if (age < 16f) {
            float t = age / 16f;
            float rr = 1.5f + 15f * easeOutCubic(t);
            ringAxes(add, m, rx, ry, rz, ux, uy, uz, rr - 0.6f, rr + 0.3f, seg(56), 0f, Q_HOT, 0f, WHITE, (1f - t) * 0.75f);
        }
        if (age > 86f) {
            float t = clamp01((age - 86f) / 14f);
            float rr = 9f * (1f - t * t) + 0.5f;
            ringAxes(add, m, rx, ry, rz, ux, uy, uz, rr - 0.1f, rr + 0.35f, seg(56), 0f, Q_ORA, 0f, WHITE, t * 0.85f);
        }

        // 9. the punch: a bolt from the fist into the wound
        if (puncher != null && age < 9f) {
            float bx = (float) (puncher.x - h.x) / sc, by = (float) (puncher.y - h.y) / sc, bz = (float) (puncher.z - h.z) / sc;
            bolt(add, m, bx, by, bz, 0f, 0f, 0f, ql == 0 ? 5 : 9, 0.45f,
                    h.start * 7 + (int) (age * 2f), 0.05f, Q_JETC, (1f - age / 9f));
        }

        ps.popPose();
    }

    // ---------------------------------------------------------------- God's Rule (domain expansion)

    public static final float DOMAIN_R = 40f;

    /** Radius of the expanding barrier, in blocks, {@code age} ticks after the cast. */
    public static float waveRadius(float age) { return DOMAIN_R * easeOutExpo(age / 50f); }

    private static final int[] SKY_ST = {10, 14, 20}, SKY_SL = {16, 24, 36};
    private static final float[][] SKY_DIR = new float[3][];
    private static final float[] SKY_COL = new float[21 * 37 * 3];
    private static final float[] SH_A = new float[21 * 37];
    private static int skyLod = -1;
    private static float skyT = -1000f;

    static {
        for (int l = 0; l < 3; l++) {
            int st = SKY_ST[l], sl = SKY_SL[l];
            float[] d = new float[(st + 1) * (sl + 1) * 3];
            for (int i = 0; i <= st; i++) {
                float phi = Mth.PI * i / st;
                for (int j = 0; j <= sl; j++) {
                    float th = Mth.TWO_PI * j / sl;
                    int o = (i * (sl + 1) + j) * 3;
                    d[o] = Mth.sin(phi) * Mth.cos(th);
                    d[o + 1] = Mth.cos(phi);
                    d[o + 2] = Mth.sin(phi) * Mth.sin(th);
                }
            }
            SKY_DIR[l] = d;
        }
    }

    /** Heaven: golden horizon, soft blue zenith, drifting clouds and a sun glow. Kept a little below white so light additive effects show. */
    private static void skyColor(float dx, float dy, float dz, float t, float[] out, int o) {
        float r, g, b;
        if (dy < 0.15f) {
            float k = clamp01((dy + 1f) / 1.15f);
            r = Mth.lerp(k, 0.92f, 0.92f);
            g = Mth.lerp(k, 0.68f, 0.80f);
            b = Mth.lerp(k, 0.30f, 0.60f);
        } else {
            float k = clamp01((dy - 0.15f) / 0.85f);
            r = Mth.lerp(k, 0.92f, 0.60f);
            g = Mth.lerp(k, 0.80f, 0.74f);
            b = Mth.lerp(k, 0.60f, 0.92f);
        }
        float n = Mth.sin(dx * 4.2f + t * 0.008f) * Mth.sin(dz * 3.6f - t * 0.006f)
                + 0.6f * Mth.sin(dy * 6f + dx * 3f + t * 0.010f)
                + 0.4f * Mth.sin(dx * 9f - dz * 8f + t * 0.004f);
        float c = clamp01(0.5f + 0.45f * n);
        c = c * c * (3f - 2f * c);
        float cloud = c * (0.55f + 0.25f * (1f - Math.abs(dy)));
        r = Mth.lerp(cloud, r, 0.97f);
        g = Mth.lerp(cloud, g, 0.95f);
        b = Mth.lerp(cloud, b, 0.90f);
        float sd = Math.max(0f, dx * 0.266f + dy * 0.878f + dz * 0.399f);
        float s2 = sd * sd, s4 = s2 * s2, s8 = s4 * s4;
        out[o] = Math.min(1f, r + s8 * 0.15f);
        out[o + 1] = Math.min(1f, g + s8 * 0.12f);
        out[o + 2] = Math.min(1f, b + s8 * 0.08f);
    }

    private static void skyVertex(int q, int idx, float[] dir, float cx, float cy, float cz, float r, float a) {
        int o = idx * 3;
        set(q, cx + dir[o] * r, cy + dir[o + 1] * r, cz + dir[o + 2] * r,
                SKY_COL[o], SKY_COL[o + 1], SKY_COL[o + 2], a);
    }

    private static void skySphere(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz,
                                  float r, float alpha, float t) {
        int l = qi(), st = SKY_ST[l], sl = SKY_SL[l];
        float[] dir = SKY_DIR[l];
        int n = (st + 1) * (sl + 1);
        // The clouds drift slowly, so recomputing every other tick is invisible and halves the cost.
        if (skyLod != l || Math.abs(t - skyT) >= 2f) {
            skyLod = l;
            skyT = t;
            for (int i = 0; i < n; i++) skyColor(dir[i * 3], dir[i * 3 + 1], dir[i * 3 + 2], t, SKY_COL, i * 3);
        }
        for (int i = 0; i < st; i++) {
            for (int j = 0; j < sl; j++) {
                int a = i * (sl + 1) + j, d = a + sl + 1;
                skyVertex(0, a, dir, cx, cy, cz, r, alpha);
                skyVertex(1, a + 1, dir, cx, cy, cz, r, alpha);
                skyVertex(2, d + 1, dir, cx, cy, cz, r, alpha);
                skyVertex(3, d, dir, cx, cy, cz, r, alpha);
                flushPC(vc, m);
            }
        }
    }

    /**
     * Energy-shield look for the barrier seen from outside: nearly clear face-on, glowing at the silhouette
     * (fresnel), with a slow shimmer. Additive.
     */
    private static void shell(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz,
                              float R, float alpha, float t) {
        int l = qi(), st = SKY_ST[l], sl = SKY_SL[l];
        float[] dir = SKY_DIR[l];
        int n = (st + 1) * (sl + 1);
        for (int i = 0; i < n; i++) {
            float dx = dir[i * 3], dy = dir[i * 3 + 1], dz = dir[i * 3 + 2];
            float px = cx + dx * R, py = cy + dy * R, pz = cz + dz * R;
            float pl = Mth.sqrt(px * px + py * py + pz * pz) + 1e-4f;
            float f = 1f - Math.abs((dx * px + dy * py + dz * pz) / pl);
            f = f * f * (0.5f + 0.5f * f);
            float shimmer = 0.85f + 0.15f * Mth.sin(t * 0.05f + dy * 6f + dx * 3f);
            SH_A[i] = alpha * (0.06f + 0.9f * f) * shimmer;
        }
        for (int i = 0; i < st; i++) {
            for (int j = 0; j < sl; j++) {
                int a = i * (sl + 1) + j, d = a + sl + 1;
                shellVertex(0, a, dir, cx, cy, cz, R);
                shellVertex(1, a + 1, dir, cx, cy, cz, R);
                shellVertex(2, d + 1, dir, cx, cy, cz, R);
                shellVertex(3, d, dir, cx, cy, cz, R);
                flushPC(vc, m);
            }
        }
    }

    private static void shellVertex(int q, int idx, float[] dir, float cx, float cy, float cz, float R) {
        int o = idx * 3;
        set(q, cx + dir[o] * R, cy + dir[o + 1] * R, cz + dir[o + 2] * R, 1f, 0.92f, 0.62f, SH_A[idx]);
    }

    /** Vertical cylinder slice at an offset. */
    private static void columnAt(VertexConsumer vc, Matrix4f m, float cx, float cz, float r, int seg,
                                 float y0, float y1, float[] c, float a0, float a1) {
        for (int i = 0; i < seg; i++) {
            float t0 = i * Mth.TWO_PI / seg, t1 = (i + 1) * Mth.TWO_PI / seg;
            float x0 = cx + Mth.cos(t0) * r, z0 = cz + Mth.sin(t0) * r, x1 = cx + Mth.cos(t1) * r, z1 = cz + Mth.sin(t1) * r;
            set(0, x0, y0, z0, c, a0);
            set(1, x1, y0, z1, c, a0);
            set(2, x1, y1, z1, c, a1);
            set(3, x0, y1, z0, c, a1);
            flushPC(vc, m);
        }
    }

    private static final int SHARD_MAX = 44;
    private static final float[] SD = new float[SHARD_MAX * 3];
    private static final float[] SD_SP = new float[SHARD_MAX], SD_SZ = new float[SHARD_MAX];

    static {
        for (int i = 0; i < SHARD_MAX; i++) {
            float dx = hash(i * 3 + 11), dy = hash(i * 3 + 12), dz = hash(i * 3 + 13);
            float l = Mth.sqrt(dx * dx + dy * dy + dz * dz) + 1e-4f;
            SD[i * 3] = dx / l; SD[i * 3 + 1] = dy / l; SD[i * 3 + 2] = dz / l;
            SD_SP[i] = 0.55f + 0.45f * Math.abs(hash(i * 7 + 3));
            SD_SZ[i] = 0.25f + 0.3f * Math.abs(hash(i * 5 + 9));
        }
    }

    /** Soft white cloud banks drifting over the ground. */
    private static void clouds(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0,
                               float rad, int n, float discR, float alpha, float t) {
        for (int i = 0; i < n; i++) {
            float a = i * Mth.TWO_PI / n + t * 0.0025f * (1f + 0.5f * hash(i));
            float rr = rad * (0.8f + 0.2f * hash(i * 3 + 1));
            float yy = y0 + 0.15f + 0.25f * Math.abs(hash(i * 5 + 2));
            float dr = discR * (0.7f + 0.3f * Math.abs(hash(i * 7 + 3)));
            ringAxes(vc, m, x0 + Mth.cos(a) * rr, yy, z0 + Mth.sin(a) * rr, 1, 0, 0, 0, 0, 1,
                    0f, dr, 8, t * 0.004f + i, WHITE, alpha, WHITE, 0f);
        }
        ringAxes(vc, m, x0, y0 + 0.12f, z0, 1, 0, 0, 0, 0, 1, 0f, rad * 0.8f, 12, t * 0.003f, WHITE, alpha * 0.8f, WHITE, 0f);
    }

    /**
     * Draws the domain. Viewers inside see a golden-sky heaven with drifting clouds and rising light; viewers
     * outside see a glowing shield with a latitude/longitude cage and a pillar of light. Everyone sees the
     * caster's rotating rings and ground sigil.
     */
    public static void drawDomain(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam,
                                  double cx, double cy, double cz, float age, int duration, float insideK) {
        camBasis(cam);
        Vec3 c = cam.getPosition();
        int ql = qi();
        float wave = waveRadius(age);
        float outFade = 1f - easeInCubic((age - (duration - 25f)) / 25f);
        // at the end the dome inhales, then collapses onto the caster
        float endT = (age - (duration - 25f)) / 25f;
        if (endT > 0f) wave *= 1f - 0.92f * easeInBack(endT);
        float x0 = (float) (cx - c.x), y0 = (float) (cy - c.y), z0 = (float) (cz - c.z);
        float camDist = Mth.sqrt(x0 * x0 + y0 * y0 + z0 * z0);
        if (camDist > wave + 160f) return;

        Matrix4f m = ps.last().pose();
        VertexConsumer glow = buf.getBuffer(FxRenderTypes.GLOW);
        VertexConsumer solid = buf.getBuffer(FxRenderTypes.VOID);

        // inside the domain the world stays as it is: no golden sky, fog or clouds around you

        if (camDist > wave - 2f && wave > 1f) {
            skySphere(solid, m, x0, y0, z0, wave, 0.5f * outFade, age);
            shell(glow, m, x0, y0, z0, wave, outFade, age);

            int lats = ql == 0 ? 3 : (ql == 1 ? 5 : 7);
            for (int i = 0; i < lats; i++) {
                float la = Mth.lerp(i / (float) (lats - 1), -0.2f, 1.35f);
                float rc = wave * Mth.cos(la), yy = y0 + wave * Mth.sin(la);
                columnAt(glow, m, x0, z0, rc, seg(64), yy - 0.1f, yy + 0.1f, GOLD, 0.55f * outFade, 0.55f * outFade);
            }
            if (ql > 1) {
                float la = -0.2f + 1.55f * ((age * 0.01f) % 1f);
                float rc = wave * Mth.cos(la), yy = y0 + wave * Mth.sin(la);
                columnAt(glow, m, x0, z0, rc, 64, yy - 0.35f, yy + 0.35f, WHITE, 0.0f, 0.0f);
                columnAt(glow, m, x0, z0, rc, 64, yy - 0.35f, yy, WHITE, 0.0f, 0.7f * outFade);
                columnAt(glow, m, x0, z0, rc, 64, yy, yy + 0.35f, WHITE, 0.7f * outFade, 0.0f);
            }
            int mer = ql == 0 ? 0 : (ql == 1 ? 4 : 8);
            for (int i = 0; i < mer; i++) {
                float ph = i * Mth.PI / mer + age * 0.004f;
                ringAxes(glow, m, x0, y0, z0, Mth.cos(ph), 0, Mth.sin(ph), 0, 1, 0,
                        wave - 0.15f, wave + 0.15f, seg(64), 0f, GOLD, 0.45f * outFade, WHITE, 0.45f * outFade);
            }
            float pulse = 1f + 0.08f * Mth.sin(age * 0.2f);
            columnAt(glow, m, x0, z0, 1.8f * pulse, seg(20), y0 + wave, y0 + wave + 90f, GOLD, 0.45f * outFade, 0f);
            columnAt(glow, m, x0, z0, 0.7f, seg(16), y0 + wave, y0 + wave + 90f, WHITE, 0.85f * outFade, 0f);
            clouds(glow, m, x0, y0, z0, wave * 0.95f, ql == 0 ? 10 : (ql == 1 ? 18 : 28), 9f, 0.35f * outFade, age);
        }

        // a wall of light riding the expanding edge
        if (age < 56f && wave > 1f) {
            float t = clamp01(age / 56f);
            float wa = (1f - t) * (1f - t);
            columnAt(glow, m, x0, z0, wave, seg(64), y0 - 1f, y0 + 4f + 18f * (1f - t), WHITE, 0.75f * wa, 0f);
            columnAt(glow, m, x0, z0, wave * 0.985f, seg(64), y0 - 1f, y0 + 9f, GOLD, 0.45f * wa, 0f);
        }

        // God's Rule: pillars of light rise one after another around the wall once it's sealed
        if (age > 46f && wave > 4f) {
            int n = ql == 0 ? 8 : (ql == 1 ? 14 : 22);
            for (int i = 0; i < n; i++) {
                float ap = Math.min(1.05f, spring((age - 46f - i * 1.3f) / 14f));
                if (ap <= 0.01f) continue;
                float an = i * Mth.TWO_PI / n + age * 0.0015f;
                float px = x0 + Mth.cos(an) * wave * 0.995f, pz = z0 + Mth.sin(an) * wave * 0.995f;
                float hgt = (45f + 25f * (0.5f + 0.5f * hash(i * 7))) * ap;
                float flick = 0.85f + 0.15f * Mth.sin(age * 0.3f + i);
                columnAt(glow, m, px, pz, 0.9f * ap, 8, y0 - 1f, y0 + hgt, GOLD, 0.35f * outFade * flick, 0f);
                columnAt(glow, m, px, pz, 0.28f * ap, 6, y0 - 1f, y0 + hgt, WHITE, 0.8f * outFade * flick, 0f);
            }
        }

        // a vast sigil across the whole floor: three rings, turning spokes and glyphs
        float sig = smooth((age - 40f) / 30f) * outFade;
        if (sig > 0.01f && wave > 6f) {
            float sy = y0 + 0.05f;
            float[] rr = {0.35f, 0.62f, 0.9f};
            for (int i = 0; i < 3; i++) {
                float R = wave * rr[i];
                ringAxes(glow, m, x0, sy, z0, 1, 0, 0, 0, 0, 1, R - 0.12f, R + 0.12f, seg(72), 0f,
                        GOLD, 0.55f * sig, WHITE, 0.55f * sig);
            }
            int spokes = ql == 0 ? 6 : 12;
            float sp = age * 0.006f;
            for (int i = 0; i < spokes; i++) {
                float an = sp + i * Mth.TWO_PI / spokes;
                float co = Mth.cos(an), si = Mth.sin(an);
                flatLine(glow, m, x0 + co * wave * 0.35f, z0 + si * wave * 0.35f, x0 + co * wave * 0.9f, z0 + si * wave * 0.9f,
                        sy, 0.08f, GOLD, 0.45f * sig);
            }
            if (ql > 0) {
                int glyphs = ql == 1 ? 12 : 24;
                float gs = 0.9f;
                for (int i = 0; i < glyphs; i++) {
                    float an = -age * 0.01f + i * Mth.TWO_PI / glyphs;
                    float gx = x0 + Mth.cos(an) * wave * 0.62f, gz = z0 + Mth.sin(an) * wave * 0.62f;
                    float ga = sig * (0.6f + 0.4f * Mth.sin(age * 0.15f + i * 0.9f));
                    // a small diamond
                    flatLine(glow, m, gx - gs, gz, gx, gz - gs, sy, 0.07f, WHITE, ga);
                    flatLine(glow, m, gx, gz - gs, gx + gs, gz, sy, 0.07f, WHITE, ga);
                    flatLine(glow, m, gx + gs, gz, gx, gz + gs, sy, 0.07f, WHITE, ga);
                    flatLine(glow, m, gx, gz + gs, gx - gs, gz, sy, 0.07f, WHITE, ga);
                }
            }
        }

        // a crown of light turning above the dome
        float cr = spring((age - 52f) / 18f) * outFade;
        if (cr > 0.01f && wave > 4f) {
            float top = y0 + wave + 7f + Mth.sin(age * 0.06f) * 0.8f;
            float s0 = age * 0.012f;
            ringAxes(glow, m, x0, top, z0, Mth.cos(s0), 0, Mth.sin(s0), -Mth.sin(s0), 0, Mth.cos(s0),
                    9f * cr, 9.4f * cr, seg(48), 0f, WHITE, 0.9f * cr, GOLD, 0.6f * cr);
            ringAxes(glow, m, x0, top, z0, 1, 0, 0, 0, Mth.cos(s0 * 2f), Mth.sin(s0 * 2f),
                    6.5f * cr, 6.75f * cr, seg(40), 0f, GOLD, 0.8f * cr, WHITE, 0.4f * cr);
            if (ql > 0) sunburst(glow, m, x0, top, z0, ql == 1 ? 10 : 16, 1f, 8f * cr, s0, GOLD, 0.25f * cr);
        }

        // ground shockwave while the barrier expands
        if (age < 50f) {
            float t = age / 50f;
            ringAxes(glow, m, x0, y0 + 0.08f, z0, 1, 0, 0, 0, 0, 1, Math.max(0.1f, wave - 1f), wave + 0.5f, seg(64), 0f,
                    GOLD, 0f, WHITE, (1f - t) * 0.85f);
        }

        // caster's rings of light, sunburst and ground sigil
        float g = smooth((age - 20f) / 30f) * outFade;
        if (g > 0.01f) {
            float cyy = y0 + 1.0f;
            float s1 = age * 0.035f, s2 = age * 0.028f + 1f, s3 = age * 0.02f;
            int rseg = seg(48);
            float[] radii = {2.2f, 3.0f, 3.8f};
            int rings = ql == 0 ? 1 : (ql == 1 ? 2 : 3);
            for (int i = 0; i < rings; i++) {
                float R = radii[i] * (0.4f + 0.6f * g);
                if (i == 0) {
                    ringAxes(glow, m, x0, cyy, z0, 1, 0, 0, 0, Mth.cos(s1), Mth.sin(s1), R, R + 0.07f, rseg, 0f, WHITE, g, GOLD, g);
                    if (ql > 1) ringAxes(glow, m, x0, cyy, z0, 1, 0, 0, 0, Mth.cos(s1), Mth.sin(s1), R - 0.25f, R, rseg, 0f, GOLD, 0f, GOLD, 0.35f * g);
                } else if (i == 1) {
                    ringAxes(glow, m, x0, cyy, z0, 0, 0, 1, Mth.cos(s2), Mth.sin(s2), 0, R, R + 0.07f, rseg, 0f, WHITE, g, GOLD, g);
                    if (ql > 1) ringAxes(glow, m, x0, cyy, z0, 0, 0, 1, Mth.cos(s2), Mth.sin(s2), 0, R - 0.25f, R, rseg, 0f, GOLD, 0f, GOLD, 0.3f * g);
                } else {
                    ringAxes(glow, m, x0, cyy, z0, 1, 0, 0, 0, 0, 1, R, R + 0.07f, rseg, s3, WHITE, g, GOLD, g);
                }
            }
            sunburst(glow, m, x0 + lx * 0.8f, cyy + ly * 0.8f, z0 + lz * 0.8f, ql == 0 ? 10 : (ql == 1 ? 14 : 22),
                    0.8f, 7f * g, age * 0.01f, GOLD, 0.30f * g);

            float sy = y0 + 0.06f;
            ringAxes(glow, m, x0, sy, z0, 1, 0, 0, 0, 0, 1, 5.8f, 6.0f, seg(48), 0f, WHITE, 0.9f * g, GOLD, 0.6f * g);
            ringAxes(glow, m, x0, sy, z0, 1, 0, 0, 0, 0, 1, 4.2f, 4.3f, seg(40), 0f, GOLD, 0.8f * g, GOLD, 0.8f * g);
            if (ql > 0) {
                float spin = -age * 0.02f;
                int tris = ql > 1 ? 2 : 1;
                for (int tr = 0; tr < tris; tr++) {
                    for (int k = 0; k < 3; k++) {
                        float a0 = spin + (tr * 3 + k * 2) * Mth.PI / 3f, a1 = spin + (tr * 3 + (k + 1) * 2) * Mth.PI / 3f;
                        flatLine(glow, m, x0 + Mth.cos(a0) * 5.8f, z0 + Mth.sin(a0) * 5.8f,
                                x0 + Mth.cos(a1) * 5.8f, z0 + Mth.sin(a1) * 5.8f, sy, 0.06f, GOLD, 0.8f * g);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- borrowed authority (Flarial / Atlas)

    private static final float[] FL_A = {1.00f, 0.27f, 0.27f}, FL_B = {0.85f, 0.10f, 0.22f};
    private static final float[] AT_A = {0.45f, 0.52f, 1.00f}, AT_B = {0.30f, 0.80f, 1.00f};

    private static float[] colA(int kind) { return kind == 0 ? FL_A : kind == 1 ? AT_A : GOLD; }

    private static float[] colB(int kind) { return kind == 0 ? FL_B : kind == 1 ? AT_B : WHITE; }

    public static final int EMPOWER_TICKS = 60;

    /** The moment of empowerment: a beam slams down, light spirals in, then bursts out in rings and rays. */
    public static void drawEmpower(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam,
                                   double px, double py, double pz, float age, int kind) {
        if (age < 0f || age > EMPOWER_TICKS) return;
        camBasis(cam);
        Vec3 c = cam.getPosition();
        float x0 = (float) (px - c.x), y0 = (float) (py - c.y), z0 = (float) (pz - c.z);
        if (x0 * x0 + y0 * y0 + z0 * z0 > far2(140f) || behind(x0, y0, z0, 40f)) return;
        int ql = qi();
        float[] A = colA(kind), Bc = colB(kind);
        float out = 1f - easeInCubic((age - 40f) / 20f);
        VertexConsumer vc = buf.getBuffer(FxRenderTypes.GLOW);
        ps.pushPose();
        ps.translate(x0, y0, z0);
        Matrix4f m = ps.last().pose();

        // beam from the heavens: slams down wide, then tightens onto the player
        if (age < 22f) {
            float t = age / 22f;
            float r = Mth.lerp(easeOutExpo(t), 2.4f, 0.35f);
            float a = (1f - t) * 0.9f;
            column(vc, m, r, seg(18), 0f, 80f, A, a * 0.55f, 0f);
            column(vc, m, r * 0.4f, seg(12), 0f, 80f, WHITE, a, 0f);
        }
        // light spiralling in
        if (age < 24f) {
            int strands = ql == 0 ? 2 : (ql == 1 ? 3 : 5);
            int pts = ql == 0 ? 12 : 20;
            float pull = easeOutCubic(age / 24f);
            for (int s = 0; s < strands; s++) {
                float ppx = 0, ppy = 0, ppz = 0;
                for (int k = 0; k <= pts; k++) {
                    float f = k / (float) pts;
                    float rad = Mth.lerp(pull, 3.2f, 0.3f) * (0.4f + 0.6f * f);
                    float ang = age * 0.35f + s * Mth.TWO_PI / strands + f * 4f;
                    float x = Mth.cos(ang) * rad, z = Mth.sin(ang) * rad, y = 0.2f + f * 2.6f;
                    if (k > 0) {
                        float ta = (1f - pull * 0.6f) * Mth.sin(f * Mth.PI) * 0.9f;
                        ribbon(vc, m, ppx, ppy, ppz, x, y, z, 0.06f, 0.06f, A, ta, Bc, ta);
                    }
                    ppx = x; ppy = y; ppz = z;
                }
            }
        }
        // burst
        if (age > 14f) {
            float t = (age - 14f) / 30f;
            if (t < 1f) {
                float e = easeOutCubic(t);
                ringAxes(vc, m, 0f, 0.08f, 0f, 1, 0, 0, 0, 0, 1, 12f * e - 0.8f, 12f * e + 0.4f, seg(56), 0f,
                        A, 0f, WHITE, (1f - t) * 0.9f);
                if (ql > 0) {
                    ringAxes(vc, m, 0f, 1.1f, 0f, rx, ry, rz, ux, uy, uz, 6f * e, 6f * e + 0.5f, seg(48), 0f,
                            WHITE, (1f - t) * 0.8f, Bc, 0f);
                    sphere(vc, m, 0f, 1.1f, 0f, 0.5f + 3.5f * e, Bc[0], Bc[1], Bc[2], (1f - t) * 0.25f);
                }
            }
            float g = smooth((age - 14f) / 6f) * out;
            sunburst(vc, m, lx * 0.6f, 1.1f + ly * 0.6f, lz * 0.6f, ql == 0 ? 10 : (ql == 1 ? 16 : 24),
                    0.5f, 2f + 5f * easeOutCubic((age - 14f) / 20f), age * 0.03f, A, 0.45f * g);
            float spin = age * 0.09f;
            ringAxes(vc, m, 0f, 1.1f, 0f, 1, 0, 0, 0, Mth.cos(spin), Mth.sin(spin), 1.6f, 1.72f, seg(40), 0f, WHITE, g, A, g);
            if (ql > 0) ringAxes(vc, m, 0f, 1.1f, 0f, 0, 0, 1, Mth.cos(spin * 0.8f), Mth.sin(spin * 0.8f), 0,
                    1.9f, 2.0f, seg(40), 0f, WHITE, g * 0.8f, Bc, g * 0.8f);
        }
        ps.popPose();
    }

    /** Subtle ever-present aura on anyone holding borrowed authority. */
    public static void drawAura(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam,
                                double px, double py, double pz, float t, int kind, float fade) {
        camBasis(cam);
        Vec3 c = cam.getPosition();
        float x0 = (float) (px - c.x), y0 = (float) (py - c.y), z0 = (float) (pz - c.z);
        if (x0 * x0 + y0 * y0 + z0 * z0 > far2(64f) || fade < 0.01f) return;
        int ql = qi();
        float[] A = colA(kind), Bc = colB(kind);
        VertexConsumer vc = buf.getBuffer(FxRenderTypes.GLOW);
        Matrix4f m = ps.last().pose();
        // breathing: quick inhale, slow exhale
        float br = 0.5f + 0.5f * Mth.sin(t * 0.15f);
        float pulse = 0.75f + 0.25f * br * br * (3f - 2f * br);
        ringAxes(vc, m, x0, y0 + 0.05f, z0, 1, 0, 0, 0, 0, 1, 0.75f, 1.0f, seg(32), t * 0.05f, WHITE, 0.7f * fade * pulse, A, 0f);
        ringAxes(vc, m, x0, y0 + 0.05f, z0, 1, 0, 0, 0, 0, 1, 0f, 0.8f, seg(24), 0f, A, 0.18f * fade, A, 0f);
        int sparks = ql == 0 ? 2 : (ql == 1 ? 3 : 5);
        for (int i = 0; i < sparks; i++) {
            float a = t * 0.12f + i * Mth.TWO_PI / sparks;
            float sy = y0 + 0.3f + 1.5f * (0.5f + 0.5f * Mth.sin(t * 0.07f + i * 1.7f));
            ringAxes(vc, m, x0 + Mth.cos(a) * 0.85f, sy, z0 + Mth.sin(a) * 0.85f, rx, ry, rz, ux, uy, uz,
                    0f, 0.14f, 6, 0f, WHITE, 0.9f * fade, Bc, 0f);
        }
        if (ql > 1) columnAt(vc, m, x0, z0, 0.55f, 16, y0, y0 + 2.4f, A, 0.12f * fade * pulse, 0f);
    }

    // ---------------------------------------------------------------- spaghettification

    private static final float[] DEEP = {0.32f, 0.08f, 0.75f};

    /**
     * Light being torn off an entity as it is stretched into a rift. Strands peel off the body and spiral in,
     * winding tighter and faster the closer they get (like matter around a real hole), shifting from white
     * through magenta to a deep violet as they fall. Bright beads race down each strand, and a collar of light
     * squeezes the body as the tide takes hold. The body itself is stretched in ClientEvents.
     */
    public static void drawSpaghetti(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam,
                                     double ex, double ey, double ez, double hx, double hy, double hz, float k, float size) {
        camBasis(cam);
        Vec3 c = cam.getPosition();
        float x0 = (float) (ex - c.x), y0 = (float) (ey - c.y), z0 = (float) (ez - c.z);
        float x1 = (float) (hx - c.x), y1 = (float) (hy - c.y), z1 = (float) (hz - c.z);
        if (x0 * x0 + y0 * y0 + z0 * z0 > far2(96f)) return;
        int ql = qi();
        VertexConsumer vc = buf.getBuffer(FxRenderTypes.GLOW);
        Matrix4f m = ps.last().pose();
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz) + 1e-4f;
        // two axes perpendicular to the stream, for the spiral
        float px = dy * lz - dz * ly, py = dz * lx - dx * lz, pz = dx * ly - dy * lx;
        float pl = Mth.sqrt(px * px + py * py + pz * pz) + 1e-4f;
        px /= pl; py /= pl; pz /= pl;
        float qx = (dy * pz - dz * py) / len, qy = (dz * px - dx * pz) / len, qz = (dx * py - dy * px) / len;
        int strands = ql == 0 ? 3 : (ql == 1 ? 5 : 8);
        int segs = ql == 0 ? 8 : (ql == 2 ? 16 : 12);
        float grow = easeOutCubic(k / 0.3f);
        float a = grow * (1f - smooth((k - 0.85f) / 0.15f)) * 0.95f;
        if (a < 0.01f) return;
        float reach = 0.25f + 0.75f * grow;
        for (int s = 0; s < strands; s++) {
            float ph = s * Mth.TWO_PI / strands + k * 11f + hash(s * 31) * 0.6f;
            float ppx = 0, ppy = 0, ppz = 0;
            for (int i = 0; i <= segs; i++) {
                float f = i / (float) segs * reach;
                // winds tighter near the hole: the angle grows like 1/r
                float r = size * 0.55f * (1f - f) * (1f - 0.45f * k);
                float an = ph + 2.5f * f / (1.05f - f);
                float co = Mth.cos(an) * r, si = Mth.sin(an) * r;
                float x = x0 + dx * f + px * co + qx * si;
                float y = y0 + dy * f + py * co + qy * si;
                float z = z0 + dz * f + pz * co + qz * si;
                if (i > 0) {
                    float f0 = (i - 1f) / segs * reach;
                    float w0 = 0.075f * size * (1f - f0), w1 = 0.075f * size * (1f - f);
                    float[] c0 = f0 < 0.5f ? WHITE : MAGENTA, c1 = f < 0.5f ? MAGENTA : DEEP;
                    ribbon(vc, m, ppx, ppy, ppz, x, y, z, w0 * 2.5f, w1 * 2.5f, c0, a * 0.25f, c1, a * 0.15f);
                    ribbon(vc, m, ppx, ppy, ppz, x, y, z, w0, w1, c0, a * (1f - f0 * 0.4f), c1, a * (1f - f * 0.4f));
                }
                ppx = x; ppy = y; ppz = z;
            }
            // a bead of light sliding down this strand
            if (ql > 0) {
                float bf = ((k * 3f + s * 0.37f) % 1f) * reach;
                float br = size * 0.55f * (1f - bf) * (1f - 0.45f * k);
                float ban = ph + 2.5f * bf / (1.05f - bf);
                float bx = x0 + dx * bf + px * Mth.cos(ban) * br + qx * Mth.sin(ban) * br;
                float by = y0 + dy * bf + py * Mth.cos(ban) * br + qy * Mth.sin(ban) * br;
                float bz = z0 + dz * bf + pz * Mth.cos(ban) * br + qz * Mth.sin(ban) * br;
                ringAxes(vc, m, bx, by, bz, rx, ry, rz, ux, uy, uz, 0f, 0.12f * size, 6, 0f, WHITE, a, MAGENTA, 0f);
            }
        }
        // the collar of light squeezing the body
        float collar = size * (1.1f - 0.6f * k);
        ringAxes(vc, m, x0, y0, z0, px, py, pz, qx, qy, qz, collar * 0.85f, collar, seg(20), k * 6f,
                WHITE, a * 0.6f, MAGENTA, 0f);
        ringAxes(vc, m, x0, y0, z0, rx, ry, rz, ux, uy, uz, 0f, size * (0.6f + 0.8f * k), 10, 0f, MAGENTA, a * 0.3f, PURPLE, 0f);
    }

    // ---------------------------------------------------------------- The Will of JayRSky

    private static final float[] WARM = {1.00f, 0.95f, 0.82f};

    /** True when a sphere of this radius around the camera-relative point is entirely behind the camera. */
    private static boolean behind(float x, float y, float z, float radius) {
        return x * lx + y * ly + z * lz < -radius;
    }

    /**
     * A white hole: the opposite of the rift. A blinding core with a lens-flare cross, rays, iridescence, light
     * pouring outward in streams and rings that keep expanding away from it.
     */
    public static void drawWhiteHole(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam,
                                     double x, double y, double z, float age, float closing, boolean lesser) {
        camBasis(cam);
        Vec3 c = cam.getPosition();
        float x0 = (float) (x - c.x), y0 = (float) (y - c.y), z0 = (float) (z - c.z);
        if (x0 * x0 + y0 * y0 + z0 * z0 > far2(160f) || behind(x0, y0, z0, 24f)) return;
        int ql = qi();
        float sc = lesser ? 0.7f : 1f;
        float appear = spring(age / 16f);
        float shut = easeInBack(closing);
        float R = 1.5f * sc * appear * (1f - shut) * (1f + 0.04f * Mth.sin(age * 0.7f));
        float a = clamp01(age / 4f) * (1f - closing);
        if (a < 0.01f) return;

        VertexConsumer vc = buf.getBuffer(FxRenderTypes.GLOW);
        ps.pushPose();
        ps.translate(x0, y0, z0);
        Matrix4f m = ps.last().pose();

        // core and glow
        ringAxes(vc, m, rx, ry, rz, ux, uy, uz, 0f, R, seg(32), 0f, WHITE, a, WHITE, a);
        ringAxes(vc, m, rx, ry, rz, ux, uy, uz, R, R * 2.6f, seg(40), 0f, WHITE, 0.9f * a, WARM, 0f);
        if (ql > 0) ringAxes(vc, m, rx, ry, rz, ux, uy, uz, R * 2.6f, R * 6.5f, seg(40), 0f, WARM, 0.22f * a, WARM, 0f);
        if (ql > 1) sphere(vc, m, 0f, 0f, 0f, R * 1.15f, 1f, 1f, 1f, 0.25f * a);

        // lens-flare cross
        float L = R * (ql == 0 ? 7f : 11f), w = R * 0.16f;
        for (int s = -1; s <= 1; s += 2) {
            ribbon(vc, m, 0f, 0f, 0f, rx * L * s, ry * L * s, rz * L * s, w, 0f, WHITE, 0.85f * a, WARM, 0f);
            ribbon(vc, m, 0f, 0f, 0f, ux * L * 0.55f * s, uy * L * 0.55f * s, uz * L * 0.55f * s, w * 0.8f, 0f,
                    WHITE, 0.7f * a, WARM, 0f);
        }

        // rays and iridescence
        sunburst(vc, m, lx * 0.4f, ly * 0.4f, lz * 0.4f, ql == 0 ? 10 : (ql == 1 ? 16 : 26), R * 0.8f,
                R * (4.5f + 0.6f * Mth.sin(age * 0.11f)), age * 0.008f, WHITE, 0.35f * a);
        if (ql > 0) hueRing(vc, m, R * 1.35f, R * 1.7f, seg(48), age * 0.02f, age * 0.01f, 0.55f * a, 0f);

        // rings expanding away forever
        int rings = ql == 0 ? 2 : 3;
        for (int i = 0; i < rings; i++) {
            float ph = (age * 0.018f + i / (float) rings) % 1f;
            float rr = R * 1.2f + 11f * sc * easeOutCubic(ph);
            ringAxes(vc, m, rx, ry, rz, ux, uy, uz, rr, rr + 0.25f, seg(48), 0f, WHITE, (1f - ph) * 0.55f * a, WARM, 0f);
        }

        // light pouring out in streams
        int streams = ql == 0 ? 10 : (ql == 1 ? 22 : SHARD_MAX);
        for (int i = 0; i < streams; i++) {
            float ph = (age * 0.025f * SD_SP[i] + i * 0.618f) % 1f;
            float d0 = R * 1.1f + 9f * sc * ph, d1 = d0 + 1.2f + 2f * ph;
            float dx = SD[i * 3], dy = SD[i * 3 + 1], dz = SD[i * 3 + 2];
            float sa = (1f - ph) * 0.8f * a;
            ribbon(vc, m, dx * d0, dy * d0, dz * d0, dx * d1, dy * d1, dz * d1, 0.06f * sc, 0f, WHITE, sa, WARM, 0f);
        }
        ps.popPose();
    }

    /**
     * A chunk being reshaped: four light pillars on its borders and a scanning plane while it waits, a white
     * curtain that falls away when the new land arrives.
     */
    public static void drawWillChunk(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam,
                                     int cx, int cz, double baseY, float age, float doneAge) {
        camBasis(cam);
        Vec3 c = cam.getPosition();
        float x0 = (float) (cx * 16 - c.x), z0 = (float) (cz * 16 - c.z), x1 = x0 + 16f, z1 = z0 + 16f;
        float yb = (float) (baseY - 24 - c.y), yt = (float) (baseY + 48 - c.y);
        float mx = x0 + 8f, mz = z0 + 8f;
        if (mx * mx + mz * mz > far2(220f)) return;
        int ql = qi();
        VertexConsumer vc = buf.getBuffer(FxRenderTypes.GLOW);
        Matrix4f m = ps.last().pose();
        float in = Math.min(1f, spring(age / 14f));

        if (doneAge < 0f) {
            float pulse = 0.7f + 0.3f * Mth.sin(age * 0.2f);
            float[][] corners = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
            for (float[] cn : corners) {
                ribbon(vc, m, cn[0], yb, cn[1], cn[0], yt, cn[1], 0.12f, 0.12f, WHITE, 0f, WHITE, 0f);
                ribbon(vc, m, cn[0], yb, cn[1], cn[0], (yb + yt) * 0.5f, cn[1], 0.1f, 0.1f, WARM, 0f, WHITE, 0.7f * in * pulse);
                ribbon(vc, m, cn[0], (yb + yt) * 0.5f, cn[1], cn[0], yt, cn[1], 0.1f, 0.1f, WHITE, 0.7f * in * pulse, WARM, 0f);
            }
            int scans = ql == 0 ? 1 : 2;
            for (int i = 0; i < scans; i++) {
                float ph = (age * 0.015f + i * 0.5f) % 1f;
                float y = yb + (yt - yb) * ph;
                float sa = in * Mth.sin(ph * Mth.PI) * 0.8f;
                flatLine(vc, m, x0, z0, x1, z0, y, 0.08f, WHITE, sa);
                flatLine(vc, m, x1, z0, x1, z1, y, 0.08f, WHITE, sa);
                flatLine(vc, m, x1, z1, x0, z1, y, 0.08f, WHITE, sa);
                flatLine(vc, m, x0, z1, x0, z0, y, 0.08f, WHITE, sa);
                if (ql > 0) {
                    set(0, x0, y, z0, WHITE, 0.07f * sa); set(1, x1, y, z0, WHITE, 0.07f * sa);
                    set(2, x1, y, z1, WHITE, 0.07f * sa); set(3, x0, y, z1, WHITE, 0.07f * sa);
                    flushPC(vc, m);
                }
            }
        } else {
            float t = clamp01(doneAge / 30f);
            float wa = (1f - t) * (1f - t) * 0.45f;
            float top = yt - (yt - yb) * easeOutCubic(t);
            float[][] walls = {{x0, z0, x1, z0}, {x1, z0, x1, z1}, {x1, z1, x0, z1}, {x0, z1, x0, z0}};
            for (float[] wl : walls) {
                set(0, wl[0], yb, wl[1], WHITE, wa); set(1, wl[2], yb, wl[3], WHITE, wa);
                set(2, wl[2], top, wl[3], WARM, 0f); set(3, wl[0], top, wl[1], WARM, 0f);
                flushPC(vc, m);
            }
        }
    }

    // ---------------------------------------------------------------- cutting the universe

    private static final float[] TT_A = {1.00f, 0.88f, 0.50f};

    /**
     * The universe cut in half, drawn like a Cleave: no screen overlay, just razor slashes in the world. One long
     * hairline races out along the blade's path, then a storm of short, crisp slashes snaps open across the cut
     * plane (sweeping outward from the caster), each a white-hot edge in a thin coloured glow. Every slash snaps open in about one tick and is gone within half a second.
     */
    public static void drawCut(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, ClientState.Cut ct, float age) {
        if (age < 0f || age > CUT_LIFE) return;
        camBasis(cam);
        Vec3 c = cam.getPosition();
        float ox = (float) (ct.ox - c.x), oy = (float) (ct.oy - c.y), oz = (float) (ct.oz - c.z);
        float reach = 200f + ct.len + ct.h;
        if (ox * ox + oy * oy + oz * oz > reach * reach) return;
        int ql = qi();
        float[] A = ct.kind == 0 ? FL_A : ct.kind == 1 ? AT_A : TT_A;
        float fx = ct.fx, fy = ct.fy, fz = ct.fz, ax = ct.ax, ay = ct.ay, az = ct.az;
        // normal of the cut plane, to scatter slashes a touch off it
        float nx = fy * az - fz * ay, ny = fz * ax - fx * az, nz = fx * ay - fy * ax;
        VertexConsumer glow = buf.getBuffer(FxRenderTypes.GLOW);
        ps.pushPose();
        ps.translate(ox, oy, oz);
        Matrix4f m = ps.last().pose();
        float d0 = 1.5f, L = ct.len;
        // giant slashes: everything drawn ~1.8x thicker and longer
        float big = 1.8f * (ct.kind == 2 ? 1.5f : 1f) * (ct.sunder ? 1.8f : 1f);
        // mountain-size cuts: the cleave scales with the cut's height (1 = the old 26-block cut)
        float mount = Math.max(1f, ct.h / 26f);

        // 1. the main stroke: a hairline that outruns the eye, then thins away
        float head = d0 + (L - d0) * easeOutCubic(age / 3f);
        float ma = 1f - smooth((age - 4f) / 8f);
        if (ma > 0.01f) {
            float mid = (d0 + head) * 0.5f;
            slash(glow, m, fx * d0, fy * d0, fz * d0, fx * mid, fy * mid, fz * mid, fx * head, fy * head, fz * head,
                    0.32f * big * (0.5f + 0.5f * mount), ma, A);
        }

        // 1b. mountain-size crescents: huge curved blades sweeping the cut's full height, one after another
        int crescents = ql == 0 ? 1 : 3;
        float Hc = ct.h * 0.95f;
        int csegs = ql == 0 ? 14 : (ql == 1 ? 22 : 32);
        for (int ci = 0; ci < crescents; ci++) {
            float frac = crescents == 1 ? 0.55f : 0.3f + 0.25f * ci;
            float la = age - (1f + ci * 1.2f);
            if (la < 0f || la > 15f) continue;
            float dC = d0 + (L - d0) * frac, bow = Hc * 0.22f;
            float sweep = easeOutCubic(la / 2f);
            float ca = (1f - smooth((la - 4f) / 11f)) * (ct.sunder ? 1f : 0.9f);
            float W = Hc * 0.035f * (ct.sunder ? 1.3f : 1f);
            float side = (ci & 1) == 0 ? 1f : -1f;
            float pxc = 0, pyc = 0, pzc = 0, pw = 0;
            int last = Math.max(1, Math.round(csegs * sweep));
            for (int i = 0; i <= last; i++) {
                float t = -1f + 2f * i / csegs;
                float tt = side * t;
                float along = dC + bow * (1f - tt * tt);
                float qx = fx * along + ax * Hc * tt, qy = fy * along + ay * Hc * tt, qz = fz * along + az * Hc * tt;
                float w = W * (float) Math.pow(Math.max(0f, 1f - t * t), 0.6f);
                if (i > 0) {
                    ribbon(glow, m, pxc, pyc, pzc, qx, qy, qz, pw * 2.6f, w * 2.6f, A, ca * 0.4f, A, ca * 0.4f);
                    ribbon(glow, m, pxc, pyc, pzc, qx, qy, qz, pw * 1.3f, w * 1.3f, A, ca * 0.8f, WHITE, ca);
                    ribbon(glow, m, pxc, pyc, pzc, qx, qy, qz, pw * 0.55f, w * 0.55f, WHITE, ca, WHITE, ca);
                }
                pxc = qx; pyc = qy; pzc = qz; pw = w;
            }
        }

        // 2. the cleave: short slashes snapping open all across the plane
        int n = Math.round((ql == 0 ? 10 : ql == 1 ? 18 : 28) * big);
        int seed = ct.start * 7919 + (int) (ct.ox * 31.0) + (int) (ct.oz * 17.0);
        float H = ct.h * 0.85f;
        for (int i = 0; i < n; i++) {
            int k = seed + i * 101;
            float u = 0.5f + 0.5f * hash(k);
            float d = d0 + 1f + (L - d0 - 1f) * u;
            float t0 = u * 5f + (0.5f + 0.5f * hash(k + 1)) * 4f;
            float la = age - t0;
            if (la < 0f || la > 9f) continue;
            float s = H * hash(k + 2), off = 0.4f * hash(k + 3);
            float phi = Mth.HALF_PI + 0.9f * hash(k + 4);
            float co = Mth.cos(phi), si = Mth.sin(phi);
            float dx = fx * co + ax * si, dy = fy * co + ay * si, dz = fz * co + az * si;
            float half = (1.6f + 2.4f * (0.5f + 0.5f * hash(k + 5))) * big * mount;
            float cx = fx * d + ax * s + nx * off, cy = fy * d + ay * s + ny * off, cz = fz * d + az * s + nz * off;
            // drawn from one end to the other in about a tick, then fades
            float grow = easeOutCubic(la / 1.2f);
            float a = 1f - smooth((la - 2.5f) / 6.5f);
            float x0 = cx - dx * half, y0 = cy - dy * half, z0 = cz - dz * half;
            float x1 = x0 + dx * half * 2f * grow, y1 = y0 + dy * half * 2f * grow, z1 = z0 + dz * half * 2f * grow;
            slash(glow, m, x0, y0, z0, (x0 + x1) * 0.5f, (y0 + y1) * 0.5f, (z0 + z1) * 0.5f, x1, y1, z1,
                    0.22f * big * (0.5f + 0.5f * mount), a, A);
        }

        // 3. the blade's thin crescent right in front of the caster
        if (age < 5f) {
            float hd = Mth.lerp(easeOutCubic(age / 3f), -1.6f, 1.6f);
            float ta = 1f - smooth((age - 2f) / 3f);
            int segs = ql == 0 ? 6 : 12;
            float r = 2.6f * Math.min(2f, big), px = 0, py = 0, pz = 0;
            for (int i = 0; i <= segs; i++) {
                float ph = hd - 1.2f + 1.2f * i / segs;
                float qx = (fx * Mth.cos(ph) + ax * Mth.sin(ph)) * r, qy = (fy * Mth.cos(ph) + ay * Mth.sin(ph)) * r,
                        qz = (fz * Mth.cos(ph) + az * Mth.sin(ph)) * r;
                if (i > 0) {
                    float w0 = 0.35f * (i - 1f) / segs, w1 = 0.35f * i / (float) segs;
                    ribbon(glow, m, px, py, pz, qx, qy, qz, w0 * 3f, w1 * 3f, A, ta * 0.35f, A, ta * 0.35f);
                    ribbon(glow, m, px, py, pz, qx, qy, qz, w0, w1, WHITE, ta, WHITE, ta);
                }
                px = qx; py = qy; pz = qz;
            }
        }
        ps.popPose();
    }

    /** How long a cut stays on screen, in ticks. */
    public static final float CUT_LIFE = 26f;

    /** One slash: tapered at both ends, a white-hot edge inside a thin coloured glow. */
    private static void slash(VertexConsumer glow, Matrix4f m,
                              float x0, float y0, float z0, float xm, float ym, float zm, float x1, float y1, float z1,
                              float w, float a, float[] col) {
        ribbon(glow, m, x0, y0, z0, xm, ym, zm, 0f, w * 2.6f, col, 0f, col, a * 0.4f);
        ribbon(glow, m, xm, ym, zm, x1, y1, z1, w * 2.6f, 0f, col, a * 0.4f, col, 0f);
        ribbon(glow, m, x0, y0, z0, xm, ym, zm, 0f, w * 1.3f, col, a * 0.8f, WHITE, a);
        ribbon(glow, m, xm, ym, zm, x1, y1, z1, w * 1.3f, 0f, WHITE, a, col, a * 0.8f);
        ribbon(glow, m, x0, y0, z0, xm, ym, zm, 0f, w * 0.55f, WHITE, a, WHITE, a);
        ribbon(glow, m, xm, ym, zm, x1, y1, z1, w * 0.55f, 0f, WHITE, a, WHITE, a);
    }

    // ---------------------------------------------------------------- the JayRSky monolith

    private static final float[] TEAL = {0.15f, 0.65f, 0.72f}, PERI = {0.35f, 0.47f, 0.85f};

    /** Beam, rings and a halo of light around the monolith's tip. Returns true when its name should be drawn. */
    public static boolean drawMonolithCrown(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float t) {
        camBasis(cam);
        Vec3 c = cam.getPosition();
        float x0 = (float) (com.trueoneabove.Monolith.CX + 0.5 - c.x), z0 = (float) (com.trueoneabove.Monolith.CZ + 0.5 - c.z);
        float top = (float) (com.trueoneabove.Monolith.TOP + 1 - c.y);
        float d2 = x0 * x0 + z0 * z0;
        if (d2 > far2(420f)) return false;
        int ql = qi();
        VertexConsumer vc = buf.getBuffer(FxRenderTypes.GLOW);
        Matrix4f m = ps.last().pose();
        float pulse = 0.8f + 0.2f * Mth.sin(t * 0.05f);
        columnAt(vc, m, x0, z0, 1.6f, seg(16), top, top + 160f, TEAL, 0.35f * pulse, 0f);
        columnAt(vc, m, x0, z0, 0.55f, seg(12), top, top + 160f, WHITE, 0.7f * pulse, 0f);
        int rings = ql == 0 ? 1 : 3;
        for (int i = 0; i < rings; i++) {
            float s = t * (0.012f + 0.006f * i) + i * 2.1f;
            float r = 5f + 2.2f * i;
            ringAxes(vc, m, x0, top + 3f, z0, Mth.cos(s), 0.35f * Mth.sin(s * 0.7f), Mth.sin(s), -Mth.sin(s), 0f, Mth.cos(s),
                    r, r + 0.18f, seg(48), 0f, WHITE, 0.75f, i == 1 ? PERI : TEAL, 0.75f);
        }
        ringAxes(vc, m, x0, top + 3f, z0, rx, ry, rz, ux, uy, uz, 0f, 9f, seg(32), 0f, TEAL, 0.25f * pulse, TEAL, 0f);
        if (ql > 0) sunburst(vc, m, x0 + lx * 0.5f, top + 3f + ly * 0.5f, z0 + lz * 0.5f, ql == 1 ? 12 : 20, 1.5f, 14f,
                t * 0.004f, TEAL, 0.22f * pulse);
        return d2 < 260f * 260f;
    }
}
