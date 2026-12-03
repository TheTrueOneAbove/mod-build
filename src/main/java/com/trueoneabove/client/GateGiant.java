package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The King's last sword: a real 3D model, not a sprite. It is built from shaded slabs: a 70-block double-edged
 * blade with a diamond cross-section and a rune-lit fuller, a gold collar, a swept crossguard set with a gem, a
 * dark grip wrapped in gold bands, and a great gem for a pommel. 96 blocks from tip to pommel.
 *
 * Its life: thousands of swords swirl into it and it forms from the tip up (a ghost of it shows the shape still to
 * fill); it hangs over the opponent under two rings of runes, turning to face the caster; a beam marks where it
 * will fall; it drops; it stands in its crater, glowing; then it burns away from the pommel down, into embers,
 * until nothing is left but the crater.
 *
 * Shading is done here (a sun, the camera's own light, a rim and a glint); the body is opaque and depth-writing,
 * so the glows drawn after it sit properly in front of and behind it.
 */
final class GateGiant {
    private GateGiant() {}

    static final float L = 96f, BLADE = 70f, HOVER = 30f;

    private static final int STEEL = 0, GOLD = 1, GRIP = 2, GEM = 3, MOLTEN = 4;
    private static final float[][] LIT = {
            {0.97f, 0.97f, 0.99f}, {1.00f, 0.93f, 0.72f}, {0.36f, 0.31f, 0.27f}, {1.00f, 0.99f, 0.95f}, {1.00f, 0.96f, 0.86f}};
    private static final float[][] SHADE = {
            {0.40f, 0.44f, 0.55f}, {0.50f, 0.38f, 0.20f}, {0.10f, 0.085f, 0.075f}, {0.97f, 0.93f, 0.84f}, {1.00f, 0.96f, 0.86f}};
    /** The sun, normalised. */
    private static final float SX = 0.375f, SY = 0.85f, SZ = 0.375f;

    /** A piece of the sword between two cross-sections along its length: 4 (across, through) points at each end. */
    private static final class Slab {
        final float s0, s1;
        final float[] a, b;
        final int mat;
        final boolean caps;

        Slab(float s0, float s1, float[] a, float[] b, int mat, boolean caps) {
            this.s0 = s0; this.s1 = s1; this.a = a; this.b = b; this.mat = mat; this.caps = caps;
        }
    }

    /** The blade's outline: half-widths at points along it (0 = the tip). */
    private static final float[] PS = {0f, 3f, 8f, 16f, 28f, 42f, 56f, 66f, 70f};
    private static final float[] PW = {0f, 1.9f, 3.3f, 3.55f, 3.7f, 3.9f, 4.15f, 4.4f, 4.55f};

    static float halfWidth(float s) {
        if (s >= BLADE) return s < 74.5f ? 7.2f : s < 88f ? 1.6f : 2.8f;
        for (int i = 1; i < PS.length; i++) {
            if (s <= PS[i]) return Mth.lerp((s - PS[i - 1]) / (PS[i] - PS[i - 1]), PW[i - 1], PW[i]);
        }
        return PW[PW.length - 1];
    }

    static float thickness(float hw) { return hw <= 0f ? 0f : hw * 0.26f + 0.05f; }

    private static float[] diamond(float hw, float tk) { return new float[]{hw, 0f, 0f, tk, -hw, 0f, 0f, -tk}; }

    private static float[] box(float c, float hw, float tk) { return new float[]{c + hw, -tk, c + hw, tk, c - hw, tk, c - hw, -tk}; }

    private static final List<Slab> MODEL = new ArrayList<>();

    static {
        for (int i = 0; i + 1 < PS.length; i++) {
            MODEL.add(new Slab(PS[i], PS[i + 1], diamond(PW[i], thickness(PW[i])), diamond(PW[i + 1], thickness(PW[i + 1])), STEEL, false));
        }
        MODEL.add(new Slab(63.5f, 70.5f, box(0f, 4.9f, 1.55f), box(0f, 5.1f, 1.62f), GOLD, true));
        MODEL.add(new Slab(70f, 74.5f, box(0f, 7.2f, 1.7f), box(0f, 7.2f, 1.7f), GOLD, true));
        for (int sg = -1; sg <= 1; sg += 2) {
            MODEL.add(new Slab(66f, 73f, box(15.2f * sg, 1.1f, 0.8f), box(7.0f * sg, 2.4f, 1.45f), GOLD, true));
            MODEL.add(new Slab(61.5f, 66f, box(16.4f * sg, 0.12f, 0.1f), box(15.2f * sg, 1.1f, 0.8f), GOLD, false));
        }
        MODEL.add(new Slab(70.9f, 73.6f, box(0f, 1.7f, 1.86f), box(0f, 1.7f, 1.86f), GEM, true));
        MODEL.add(new Slab(74.5f, 88f, box(0f, 1.45f, 1.45f), box(0f, 1.45f, 1.45f), GRIP, true));
        for (float b : new float[]{77f, 81f, 85f}) {
            MODEL.add(new Slab(b, b + 1.2f, box(0f, 1.72f, 1.72f), box(0f, 1.72f, 1.72f), GOLD, true));
        }
        MODEL.add(new Slab(87.6f, 90f, box(0f, 2.0f, 2.0f), box(0f, 2.8f, 2.8f), GOLD, true));
        MODEL.add(new Slab(90f, 93.4f, diamond(1.6f, 1.6f), diamond(2.9f, 2.9f), GEM, false));
        MODEL.add(new Slab(93.4f, 96f, diamond(2.9f, 2.9f), diamond(0.05f, 0.05f), GEM, false));
    }

    // ---------------------------------------------------------------- where it is

    /** Height of the tip at time t (ticks since the cast, with the partial tick). */
    static double tipY(GateClient.G g, float t) {
        double ground = g.ay;
        double sink = g.craterD > 0 ? g.craterD + 3.0D : 3.0D;
        float calm = 1f - Fx.smooth((t - (GateClient.DROP_FROM - 10)) / 10f);
        double hover = ground + HOVER + 0.4D * Math.sin(t * 0.08D) * calm;
        if (t < GateClient.DROP_FROM) return hover;
        float e = Fx.clamp01((t - GateClient.DROP_FROM) / (float) (GateClient.FINALE_HIT - GateClient.DROP_FROM));
        return Mth.lerp(Fx.easeInCubic(e), ground + HOVER, ground - sink);
    }

    /** How much of the sword exists, measured from the tip (0..L): formed by the swirl, burned away at the end. */
    static float top(GateClient.G g, float t) {
        float formed = L * Fx.smooth((t - GateClient.FORGE_FROM) / (float) (GateClient.FORGE_TO - GateClient.FORGE_FROM));
        if (t >= GateClient.DISSOLVE_FROM) {
            formed = Math.min(formed, L * (1f - Fx.smooth((t - GateClient.DISSOLVE_FROM) / (float) (GateClient.SWORD_GONE - GateClient.DISSOLVE_FROM))));
        }
        if (g.end >= 0 && !g.finaleHit) formed = Math.min(formed, L * (1f - Fx.smooth((t - (g.end - g.start - g.held)) / 20f)));
        return Math.max(0f, formed);
    }

    /** Across (W) and through (K) the blade, horizontal: it slowly turns as it forms, then faces the caster. */
    static void basis(GateClient.G g, float t, float[] out) {
        double dx = g.ox - g.ax, dz = g.oz - g.az, l = Math.sqrt(dx * dx + dz * dz);
        double face = l < 1.0E-3D ? 0.0D : Math.atan2(dz, dx);
        float settle = 1f - Fx.smooth((t - GateClient.FORGE_FROM) / (float) (GateClient.DROP_FROM - GateClient.FORGE_FROM));
        double yaw = face + 1.7D * settle * settle;
        float kx = (float) Math.cos(yaw), kz = (float) Math.sin(yaw);
        out[0] = -kz; out[1] = kx; out[2] = kx; out[3] = kz;
    }

    // ---------------------------------------------------------------- drawing

    private static float tx, ty, tz, wx, wz, kx, kz;
    private static final float[] A = new float[12], B = new float[12], P = new float[3], Q = new float[3], WK = new float[4];

    private static void at(float s, float w, float k, float[] out, int o) {
        out[o] = tx + wx * w + kx * k;
        out[o + 1] = ty + s;
        out[o + 2] = tz + wz * w + kz * k;
    }

    static void draw(GateClient.G g, float t, float pt, Vec3 cam, Matrix4f m, VertexConsumer solid, VertexConsumer add) {
        if (!g.finaleSet || t < GateClient.SWIRL_FROM) return;
        double ax = Mth.lerp(pt, g.pax, g.ax), ay = Mth.lerp(pt, g.pay, g.ay), az = Mth.lerp(pt, g.paz, g.az);
        double tip = tipY(g, t);
        tx = (float) (ax - cam.x); ty = (float) (tip - cam.y); tz = (float) (az - cam.z);
        basis(g, t, WK);
        wx = WK[0]; wz = WK[1]; kx = WK[2]; kz = WK[3];
        float top = top(g, t);
        float pulse = 0.86f + 0.14f * Mth.sin(t * 0.27f);
        float forming = Fx.smooth((t - GateClient.SWIRL_FROM) / 12f) * (1f - Fx.smooth((t - GateClient.FORGE_TO) / 6f));

        // 1. the body
        if (top > 0.01f) for (Slab sl : MODEL) slab(solid, m, sl, top);

        // 2. its light: edges, the runes in the fuller, a glow along it, flares at the guard and the pommel
        float bladeTop = Math.min(top, BLADE);
        if (bladeTop > 0.3f) {
            edges(add, m, 0f, bladeTop, 0.3f, 1f, 0.99f, 0.95f, 0.95f * pulse);
            edges(add, m, 0f, bladeTop, 1.15f, 1f, 0.93f, 0.80f, 0.28f * pulse);
            runes(add, m, t, bladeTop, pulse);
            for (float s = 5f; s < bladeTop; s += 9f) {
                at(s, 0f, 0f, P, 0);
                GateClient.billboard(add, m, P[0], P[1], P[2], 8.5f, GateClient.GLOW_U, GateClient.GLOW_V,
                        GateClient.GLOW_U + GateClient.C128, GateClient.GLOW_V + GateClient.C128, 1f, 0.94f, 0.82f, 0.11f);
            }
            if (t < GateClient.DROP_FROM + 4) {
                // a band of light running up the blade, over and over: it's charging
                float sb = (t * 1.7f) % 95f - 12f;
                if (sb > 0f && sb < bladeTop) {
                    float hw = halfWidth(sb) + 0.4f;
                    at(sb, -hw, 0f, P, 0);
                    at(sb, hw, 0f, Q, 0);
                    ribbon(add, m, P, Q, 0.9f, 1f, 0.98f, 0.92f, 0.55f);
                }
            }
        }
        if (top > 72f) {
            at(72.3f, 0f, 0f, P, 0);
            flare(add, m, P, 10f * pulse, 0.85f);
            GateClient.billboard(add, m, P[0], P[1], P[2], 20f, GateClient.GLOW_U, GateClient.GLOW_V,
                    GateClient.GLOW_U + GateClient.C128, GateClient.GLOW_V + GateClient.C128, 1f, 0.9f, 0.7f, 0.22f);
        }
        if (top > 92f) {
            at(93f, 0f, 0f, P, 0);
            flare(add, m, P, 9f * pulse, 0.8f);
        }

        // 3. while forming: the ghost of what's still to come, and a ring of light where it's being made
        if (forming > 0.01f) {
            if (top < BLADE) edges(add, m, top, BLADE, 0.28f, 1f, 0.95f, 0.85f, 0.32f * forming);
            if (top < 72f) { at(72.3f, 0f, 0f, P, 0); flare(add, m, P, 6f, 0.25f * forming); }
            if (top < 92f) { at(93f, 0f, 0f, P, 0); flare(add, m, P, 5f, 0.2f * forming); }
        }
        boolean dissolving = t >= GateClient.DISSOLVE_FROM;
        if (top > 0.2f && top < L - 0.2f && (forming > 0.01f || dissolving)) {
            float hw = halfWidth(top);
            at(top, 0f, 0f, P, 0);
            flatQuad(add, m, P, hw * 2.4f + 2f, t * 0.08f, GateClient.RING_U, GateClient.GLOW_V, GateClient.RING_U + GateClient.C128,
                    GateClient.GLOW_V + GateClient.C128, 1f, 0.97f, 0.9f, 0.85f);
            flare(add, m, P, 5f + hw * 1.6f, 0.9f);
        }

        // 4. the halos: one flat round the guard, one standing behind the hilt
        float halo = Fx.smooth((t - GateClient.FORGE_FROM) / 12f) * (1f - Fx.smooth((t - GateClient.DROP_FROM) / 5f));
        if (halo > 0.01f && top > 1f) {
            at(72.3f, 0f, 0f, P, 0);
            flatQuad(add, m, P, 23f, t * 0.012f, GateClient.DIAL_U0, GateClient.DIAL_V0, GateClient.DIAL_U1, GateClient.DIAL_V1,
                    1f, 0.96f, 0.86f, 0.75f * halo);
            at(84f, 0f, -2.5f, P, 0);
            float sp = -t * 0.01f, c = Mth.cos(sp) * 14f, s = Mth.sin(sp) * 14f;
            GateClient.quad(add, m, P[0], P[1], P[2], wx * c, s, wz * c, -wx * s, c, -wz * s,
                    GateClient.DIAL_U0, GateClient.DIAL_V0, GateClient.DIAL_U1, GateClient.DIAL_V1, 1f, 0.96f, 0.86f, 0.6f * halo);
        }

        // 5. the mark: a beam from the tip to where it will strike, and a circle on the ground
        float mark = Fx.smooth((t - (GateClient.DROP_FROM - 14)) / 8f) * (1f - Fx.smooth((t - GateClient.FINALE_HIT) / 2f));
        float gx = (float) (ax - cam.x), gy = (float) (ay - cam.y), gz = (float) (az - cam.z);
        if (mark > 0.01f) {
            P[0] = gx; P[1] = gy; P[2] = gz;
            Q[0] = tx; Q[1] = ty; Q[2] = tz;
            ribbon(add, m, P, Q, 1.1f + 1.6f * mark, 1f, 0.98f, 0.92f, 0.6f * mark);
            ribbon(add, m, P, Q, 5f, 1f, 0.9f, 0.7f, 0.14f * mark);
            P[1] = gy + 0.15f;
            float rr = Math.min(g.craterR > 0 ? g.craterR : 10, 18) + 2f;
            flatQuad(add, m, P, rr / 0.958f, -t * 0.03f, GateClient.DIAL_U0, GateClient.DIAL_V0, GateClient.DIAL_U1, GateClient.DIAL_V1,
                    1f, 0.97f, 0.9f, 0.9f * mark);
            flare(add, m, P, 6f * mark, 0.8f);
        }

        // 6. falling: afterimages above it
        if (t >= GateClient.DROP_FROM && t < GateClient.FINALE_HIT) {
            for (int k = 1; k <= 3; k++) {
                float dy = (float) (tipY(g, t - 0.7f * k) - tip);
                ty += dy;
                edges(add, m, 0f, bladeTop, 0.6f, 1f, 0.95f, 0.85f, 0.32f / k);
                ty -= dy;
            }
        }

        // 7. after the strike: the crater glows under it
        if (g.finaleHit) {
            float since = t - GateClient.FINALE_HIT;
            float glow = (0.35f + 0.65f * (float) Math.exp(-since / 30f)) * (1f - Fx.smooth((t - GateClient.SWORD_GONE) / 12f));
            if (glow > 0.01f) {
                P[0] = gx; P[1] = gy - Math.max(0, g.craterD - 1) + 0.3f; P[2] = gz;
                float rr = Math.min(g.craterR > 0 ? g.craterR : 8, 16) * 1.4f;
                flatQuad(add, m, P, rr, 0f, GateClient.GLOW_U, GateClient.GLOW_V, GateClient.GLOW_U + GateClient.C128,
                        GateClient.GLOW_V + GateClient.C128, 1f, 0.86f, 0.62f, 0.75f * glow);
                if (top > 1f) {
                    flatQuad(add, m, P, 9f + Mth.sin(t * 0.3f), t * 0.05f, GateClient.RING_U, GateClient.GLOW_V,
                            GateClient.RING_U + GateClient.C128, GateClient.GLOW_V + GateClient.C128, 1f, 0.92f, 0.75f, 0.6f * glow);
                }
            }
        }
    }

    /** One slab of the body, cut off at {@code top}: a cut shows as a glowing cross-section. */
    private static void slab(VertexConsumer vc, Matrix4f m, Slab sl, float top) {
        if (sl.s0 >= top) return;
        float s1 = Math.min(sl.s1, top);
        float f = (s1 - sl.s0) / (sl.s1 - sl.s0);
        boolean cut = s1 < sl.s1 - 1.0E-3f;
        for (int j = 0; j < 4; j++) {
            at(sl.s0, sl.a[2 * j], sl.a[2 * j + 1], A, 3 * j);
            at(s1, Mth.lerp(f, sl.a[2 * j], sl.b[2 * j]), Mth.lerp(f, sl.a[2 * j + 1], sl.b[2 * j + 1]), B, 3 * j);
        }
        float cx = 0f, cy = 0f, cz = 0f;
        for (int j = 0; j < 12; j += 3) { cx += A[j] + B[j]; cy += A[j + 1] + B[j + 1]; cz += A[j + 2] + B[j + 2]; }
        cx *= 0.125f; cy *= 0.125f; cz *= 0.125f;
        for (int j = 0; j < 4; j++) {
            int j1 = (j + 1) & 3;
            face(vc, m, A, 3 * j, A, 3 * j1, B, 3 * j1, B, 3 * j, cx, cy, cz, sl.mat);
        }
        if (sl.caps) face(vc, m, A, 0, A, 3, A, 6, A, 9, cx, cy, cz, sl.mat);
        if (sl.caps || cut) face(vc, m, B, 0, B, 3, B, 6, B, 9, cx, cy, cz, cut ? MOLTEN : sl.mat);
    }

    private static void face(VertexConsumer vc, Matrix4f m, float[] p0, int i0, float[] p1, int i1, float[] p2, int i2,
                             float[] p3, int i3, float cx, float cy, float cz, int mat) {
        float x0 = p0[i0], y0 = p0[i0 + 1], z0 = p0[i0 + 2], x1 = p1[i1], y1 = p1[i1 + 1], z1 = p1[i1 + 2];
        float x2 = p2[i2], y2 = p2[i2 + 1], z2 = p2[i2 + 2], x3 = p3[i3], y3 = p3[i3 + 1], z3 = p3[i3 + 2];
        // the normal from the diagonals (still right where an edge has shrunk to a point)
        float ax = x2 - x0, ay = y2 - y0, az = z2 - z0, bx = x3 - x1, by = y3 - y1, bz = z3 - z1;
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float nl = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1.0E-6f) return;
        nx /= nl; ny /= nl; nz /= nl;
        float mx = (x0 + x1 + x2 + x3) * 0.25f, my = (y0 + y1 + y2 + y3) * 0.25f, mz = (z0 + z1 + z2 + z3) * 0.25f;
        if (nx * (mx - cx) + ny * (my - cy) + nz * (mz - cz) < 0f) { nx = -nx; ny = -ny; nz = -nz; }
        float r, g, b;
        if (mat == GEM || mat == MOLTEN) {
            r = LIT[mat][0]; g = LIT[mat][1]; b = LIT[mat][2];
        } else {
            float vl = Mth.sqrt(mx * mx + my * my + mz * mz) + 1.0E-4f;
            float vx = -mx / vl, vy = -my / vl, vz = -mz / vl;
            float ndl = Math.max(0f, nx * SX + ny * SY + nz * SZ), ndv = nx * vx + ny * vy + nz * vz;
            float lit = Mth.clamp(0.2f + 0.55f * ndl + 0.38f * Math.max(0f, ndv), 0f, 1f);
            float rim = (float) Math.pow(1f - Math.min(1f, Math.abs(ndv)), 4.0D) * 0.32f;
            float hx = SX + vx, hy = SY + vy, hz = SZ + vz, hl = Mth.sqrt(hx * hx + hy * hy + hz * hz) + 1.0E-4f;
            float spec = (float) Math.pow(Math.max(0f, (nx * hx + ny * hy + nz * hz) / hl), mat == STEEL ? 28.0D : 14.0D)
                    * (mat == GRIP ? 0.08f : 0.7f);
            float[] lo = SHADE[mat], hi = LIT[mat];
            r = Math.min(1f, lo[0] + (hi[0] - lo[0]) * lit + rim + spec);
            g = Math.min(1f, lo[1] + (hi[1] - lo[1]) * lit + rim + spec);
            b = Math.min(1f, lo[2] + (hi[2] - lo[2]) * lit + rim + spec);
        }
        vc.vertex(m, x0, y0, z0).color(r, g, b, 1f).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, 1f).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, 1f).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, 1f).endVertex();
    }

    /** The two cutting edges between s0 and s1, as soft lines of light w wide. */
    private static void edges(VertexConsumer add, Matrix4f m, float s0, float s1, float w, float r, float g, float b, float a) {
        if (s1 <= s0 || a < 0.005f) return;
        for (int i = 0; i + 1 < PS.length; i++) {
            float lo = Math.max(PS[i], s0), hi = Math.min(PS[i + 1], s1);
            if (hi <= lo) continue;
            float wl = halfWidth(lo), wh = halfWidth(hi);
            for (int sg = -1; sg <= 1; sg += 2) {
                at(lo, wl * sg, 0f, P, 0);
                at(hi, wh * sg, 0f, Q, 0);
                ribbon(add, m, P, Q, w, r, g, b, a);
            }
        }
    }

    /** The runes down the fuller, on the side facing the camera; they light up as the blade forms. */
    private static void runes(VertexConsumer add, Matrix4f m, float t, float bladeTop, float pulse) {
        float s0 = 10f, s1 = Math.min(62f, bladeTop);
        if (s1 <= s0 + 0.2f) return;
        at(36f, 0f, 0f, P, 0);
        float side = (kx * -P[0] + kz * -P[2]) >= 0f ? 1f : -1f;
        float sm = (s0 + s1) * 0.5f, kk = side * (thickness(halfWidth(sm)) + 0.05f);
        at(sm, 0f, kk, P, 0);
        float vTop = GateClient.RUNE_V1 + (GateClient.RUNE_V0 - GateClient.RUNE_V1) * (s1 - 10f) / 52f;
        float hl = (s1 - s0) * 0.5f;
        GateClient.quad(add, m, P[0], P[1], P[2], wx * 0.8f, 0f, wz * 0.8f, 0f, hl, 0f,
                GateClient.RUNE_U0, vTop, GateClient.RUNE_U1, GateClient.RUNE_V1, 1f, 0.97f, 0.88f, 0.9f * pulse);
    }

    /** A soft line of light from p to q, w wide, always turned to face the camera. */
    static void ribbon(VertexConsumer add, Matrix4f m, float[] p, float[] q, float w, float r, float g, float b, float a) {
        float dx = q[0] - p[0], dy = q[1] - p[1], dz = q[2] - p[2];
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-4f) return;
        dx /= len; dy /= len; dz /= len;
        float mx = (p[0] + q[0]) * 0.5f, my = (p[1] + q[1]) * 0.5f, mz = (p[2] + q[2]) * 0.5f;
        float sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
        float sl = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1.0E-4f) { sx = GateClient.rx; sy = GateClient.ry; sz = GateClient.rz; } else { sx /= sl; sy /= sl; sz /= sl; }
        float h = len * 0.5f;
        GateClient.quad(add, m, mx, my, mz, sx * w, sy * w, sz * w, dx * h, dy * h, dz * h,
                GateClient.BEAM_U0, GateClient.BEAM_VM, GateClient.BEAM_U1, GateClient.BEAM_VM, r, g, b, a);
    }

    private static void flare(VertexConsumer add, Matrix4f m, float[] p, float size, float a) {
        GateClient.billboard(add, m, p[0], p[1], p[2], size, GateClient.FLARE_U, GateClient.GLOW_V,
                GateClient.FLARE_U + GateClient.C128, GateClient.GLOW_V + GateClient.C128, 1f, 0.98f, 0.92f, a);
    }

    /** A sprite lying flat (horizontal), turned by {@code spin}. */
    static void flatQuad(VertexConsumer add, Matrix4f m, float[] p, float size, float spin,
                         float u0, float v0, float u1, float v1, float r, float g, float b, float a) {
        float c = Mth.cos(spin) * size, s = Mth.sin(spin) * size;
        GateClient.quad(add, m, p[0], p[1], p[2], c, 0f, s, -s, 0f, c, u0, v0, u1, v1, r, g, b, a);
    }
}
