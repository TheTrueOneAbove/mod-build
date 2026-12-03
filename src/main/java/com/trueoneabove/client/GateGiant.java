package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;


/**
 * The King's last sword: the Gate's light-gold sword (GateSword's pixel art) made enormous and solid, like a held
 * item in Minecraft: every pixel a block of gold one pixel thick, the pixel grid turned on its corner because the
 * blade runs along the sprite's diagonal. 96 blocks from tip to pommel.
 *
 * Its life: thousands of swords swirl into it and it forms pixel by pixel from the tip up (a ghost of its outline
 * shows the shape still to fill); it hangs over the opponent under two rings of runes, turning to face the caster;
 * a beam marks where it will fall; it drops; it stands in its crater, glowing; then it burns away from the pommel
 * down, into embers, until nothing is left but the crater.
 *
 * Shading is done here (a sun, the camera's own light, a rim and a glint); the body is opaque and depth-writing,
 * so the glows drawn after it sit properly in front of and behind it.
 */
final class GateGiant {
    private GateGiant() {}

    static final float L = 96f, HOVER = 30f;

    /** The sun, normalised. */
    private static final float SX = 0.375f, SY = 0.85f, SZ = 0.375f;
    private static final int MOLTEN = 0xFFF6DC;

    /**
     * The model, in blocks: each pixel's four corners as (s, w) pairs (s along the sword from the tip, w across
     * it), its middle's s, its colour, and the index of its four neighbours' pixels (-1: none).
     */
    private static final float[] VC;
    private static final float[] VS;
    private static final int[] VCOL, VNB;
    private static final int NV;
    /** Blocks per pixel, and half the thickness (half a pixel). */
    static final float PIX, TH;
    /** Where the blade ends and the guard begins, the guard's middle, and the pommel's. */
    static final float BLADE, GUARD, POMMEL;
    private static final float[] HW = new float[(int) L + 2];

    static {
        float r2 = (float) Math.sqrt(2.0D);
        int[] index = new int[256];
        java.util.Arrays.fill(index, -1);
        int n = 0;
        for (int i = 0; i < 256; i++) if (GateSword.RGB[i] >= 0) index[i] = n++;
        NV = n;
        VC = new float[n * 8]; VS = new float[n]; VCOL = new int[n]; VNB = new int[n * 4];
        // pixel space: s from the tip corner (16, 0) along the diagonal, w across it from the middle (8, 8)
        float maxS = 0f;
        float[] raw = new float[n * 8];
        int[] cx = {0, 1, 1, 0}, cy = {0, 0, 1, 1};
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int v = index[y * 16 + x];
                if (v < 0) continue;
                for (int c = 0; c < 4; c++) {
                    float X = x + cx[c], Y = y + cy[c];
                    raw[v * 8 + c * 2] = (16f - X + Y) / r2;
                    raw[v * 8 + c * 2 + 1] = (X - 8f + Y - 8f) / r2;
                    maxS = Math.max(maxS, raw[v * 8 + c * 2]);
                }
                VCOL[v] = GateSword.RGB[y * 16 + x];
                VNB[v * 4] = x < 15 ? index[y * 16 + x + 1] : -1;
                VNB[v * 4 + 1] = x > 0 ? index[y * 16 + x - 1] : -1;
                VNB[v * 4 + 2] = y > 0 ? index[(y - 1) * 16 + x] : -1;
                VNB[v * 4 + 3] = y < 15 ? index[(y + 1) * 16 + x] : -1;
            }
        }
        float scale = L / maxS;
        PIX = scale;
        TH = scale * 0.5f;
        float blade = L, guardSum = 0f, pommelSum = 0f;
        int guardN = 0, pommelN = 0;
        for (int v = 0; v < n; v++) {
            float sm = 0f;
            for (int k = 0; k < 8; k++) VC[v * 8 + k] = raw[v * 8 + k] * scale;
            for (int c = 0; c < 4; c++) sm += VC[v * 8 + c * 2] * 0.25f;
            VS[v] = sm;
        }
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int v = index[y * 16 + x];
                if (v < 0) continue;
                char ch = GateSword.CH[y * 16 + x];
                if ((ch == 'k' || ch == 's') && VS[v] < 0.8f * L) { blade = Math.min(blade, VS[v] - scale * 0.5f); guardSum += VS[v]; guardN++; }
                if (VS[v] > 0.86f * L) { pommelSum += VS[v]; pommelN++; }
            }
        }
        BLADE = blade;
        GUARD = guardN > 0 ? guardSum / guardN : 0.72f * L;
        POMMEL = pommelN > 0 ? pommelSum / pommelN : 0.94f * L;
        // half its width at each block along it (for the glows and the embers)
        for (int i = 0; i < HW.length; i++) {
            float w = 0f;
            for (int v = 0; v < n; v++) {
                if (Math.abs(VS[v] - i) > scale * 0.75f) continue;
                for (int c = 0; c < 4; c++) w = Math.max(w, Math.abs(VC[v * 8 + c * 2 + 1]));
            }
            HW[i] = w;
        }
    }

    static float halfWidth(float s) { return HW[Mth.clamp(Math.round(s), 0, HW.length - 1)]; }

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
    private static final float[] A = new float[12], P = new float[3], Q = new float[3], WK = new float[4];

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

        // 1. the body: pixel by pixel, up to `top` (the last row still forming, or burning, glows molten)
        if (top > 0.01f) body(solid, m, top);

        // 2. its light: edges, a glow along it, flares at the guard and the pommel
        float bladeTop = Math.min(top, BLADE);
        if (bladeTop > 0.3f) {
            edges(add, m, 0f, bladeTop, 0.3f, 1f, 0.99f, 0.95f, 0.95f * pulse);
            edges(add, m, 0f, bladeTop, 1.15f, 1f, 0.93f, 0.80f, 0.28f * pulse);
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
        if (top > GUARD) {
            at(GUARD, 0f, 0f, P, 0);
            flare(add, m, P, 10f * pulse, 0.85f);
            GateClient.billboard(add, m, P[0], P[1], P[2], 20f, GateClient.GLOW_U, GateClient.GLOW_V,
                    GateClient.GLOW_U + GateClient.C128, GateClient.GLOW_V + GateClient.C128, 1f, 0.9f, 0.7f, 0.22f);
        }
        if (top > POMMEL) {
            at(POMMEL, 0f, 0f, P, 0);
            flare(add, m, P, 9f * pulse, 0.8f);
        }

        // 3. while forming: the ghost of what's still to come, and a ring of light where it's being made
        if (forming > 0.01f) {
            if (top < BLADE) edges(add, m, top, BLADE, 0.28f, 1f, 0.95f, 0.85f, 0.32f * forming);
            if (top < GUARD) { at(GUARD, 0f, 0f, P, 0); flare(add, m, P, 6f, 0.25f * forming); }
            if (top < POMMEL) { at(POMMEL, 0f, 0f, P, 0); flare(add, m, P, 5f, 0.2f * forming); }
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
            at(GUARD, 0f, 0f, P, 0);
            flatQuad(add, m, P, 23f, t * 0.012f, GateClient.DIAL_U0, GateClient.DIAL_V0, GateClient.DIAL_U1, GateClient.DIAL_V1,
                    1f, 0.96f, 0.86f, 0.75f * halo);
            at((GUARD + POMMEL) * 0.5f, 0f, -TH - 0.5f, P, 0);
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

    /** The pixels of the sword up to {@code top}: their two faces, and their sides wherever no pixel is next to them. */
    private static void body(VertexConsumer vc, Matrix4f m, float top) {
        for (int v = 0; v < NV; v++) {
            float sv = VS[v];
            if (sv > top) continue;
            int col = sv > top - PIX ? MOLTEN : VCOL[v];
            int b = v * 8;
            for (int c = 0; c < 4; c++) at(VC[b + c * 2], VC[b + c * 2 + 1], TH, A, c * 3);
            at(sv, (VC[b + 1] + VC[b + 3] + VC[b + 5] + VC[b + 7]) * 0.25f, 0f, P, 0);
            face(vc, m, A, 0, A, 3, A, 6, A, 9, P[0], P[1], P[2], col);
            for (int c = 0; c < 4; c++) at(VC[b + c * 2], VC[b + c * 2 + 1], -TH, A, c * 3);
            face(vc, m, A, 0, A, 3, A, 6, A, 9, P[0], P[1], P[2], col);
            // sides (+x, -x, up, down): corners 1-2, 3-0, 0-1, 2-3 (a cut through the sword glows molten)
            for (int side = 0; side < 4; side++) {
                int nb = VNB[v * 4 + side];
                if (nb >= 0 && VS[nb] <= top) continue;
                int c0, c1;
                switch (side) {
                    case 0 -> { c0 = 1; c1 = 2; }
                    case 1 -> { c0 = 3; c1 = 0; }
                    case 2 -> { c0 = 0; c1 = 1; }
                    default -> { c0 = 2; c1 = 3; }
                }
                at(VC[b + c0 * 2], VC[b + c0 * 2 + 1], TH, A, 0);
                at(VC[b + c1 * 2], VC[b + c1 * 2 + 1], TH, A, 3);
                at(VC[b + c1 * 2], VC[b + c1 * 2 + 1], -TH, A, 6);
                at(VC[b + c0 * 2], VC[b + c0 * 2 + 1], -TH, A, 9);
                face(vc, m, A, 0, A, 3, A, 6, A, 9, P[0], P[1], P[2], nb >= 0 ? MOLTEN : col);
            }
        }
    }

    private static void face(VertexConsumer vc, Matrix4f m, float[] p0, int i0, float[] p1, int i1, float[] p2, int i2,
                             float[] p3, int i3, float cx, float cy, float cz, int rgb) {
        float x0 = p0[i0], y0 = p0[i0 + 1], z0 = p0[i0 + 2], x1 = p1[i1], y1 = p1[i1 + 1], z1 = p1[i1 + 2];
        float x2 = p2[i2], y2 = p2[i2 + 1], z2 = p2[i2 + 2], x3 = p3[i3], y3 = p3[i3 + 1], z3 = p3[i3 + 2];
        float ax = x2 - x0, ay = y2 - y0, az = z2 - z0, bx = x3 - x1, by = y3 - y1, bz = z3 - z1;
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float nl = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1.0E-6f) return;
        nx /= nl; ny /= nl; nz /= nl;
        float mx = (x0 + x1 + x2 + x3) * 0.25f, my = (y0 + y1 + y2 + y3) * 0.25f, mz = (z0 + z1 + z2 + z3) * 0.25f;
        if (nx * (mx - cx) + ny * (my - cy) + nz * (mz - cz) < 0f) { nx = -nx; ny = -ny; nz = -nz; }
        float br = (rgb >> 16 & 255) / 255f, bg = (rgb >> 8 & 255) / 255f, bb = (rgb & 255) / 255f;
        float r, g, b;
        if (rgb == MOLTEN) {
            r = br; g = bg; b = bb;
        } else {
            float vl = Mth.sqrt(mx * mx + my * my + mz * mz) + 1.0E-4f;
            float vx = -mx / vl, vy = -my / vl, vz = -mz / vl;
            float ndl = Math.max(0f, nx * SX + ny * SY + nz * SZ), ndv = nx * vx + ny * vy + nz * vz;
            float lit = Mth.clamp(0.42f + 0.38f * ndl + 0.3f * Math.max(0f, ndv), 0f, 1.1f);
            float rim = (float) Math.pow(1f - Math.min(1f, Math.abs(ndv)), 4.0D) * 0.25f;
            float hx = SX + vx, hy = SY + vy, hz = SZ + vz, hl = Mth.sqrt(hx * hx + hy * hy + hz * hz) + 1.0E-4f;
            float spec = (float) Math.pow(Math.max(0f, (nx * hx + ny * hy + nz * hz) / hl), 18.0D) * 0.45f;
            r = Math.min(1f, br * lit + rim + spec);
            g = Math.min(1f, bg * lit + rim * 0.95f + spec);
            b = Math.min(1f, bb * lit + rim * 0.8f + spec * 0.9f);
        }
        vc.vertex(m, x0, y0, z0).color(r, g, b, 1f).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, 1f).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, 1f).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, 1f).endVertex();
    }

    /** The two cutting edges between s0 and s1, as soft lines of light w wide. */
    private static void edges(VertexConsumer add, Matrix4f m, float s0, float s1, float w, float r, float g, float b, float a) {
        if (s1 <= s0 || a < 0.005f) return;
        float step = 6f;
        for (float lo = s0; lo < s1; lo += step) {
            float hi = Math.min(s1, lo + step);
            float wl = halfWidth(lo), wh = halfWidth(hi);
            for (int sg = -1; sg <= 1; sg += 2) {
                at(lo, wl * sg, 0f, P, 0);
                at(hi, wh * sg, 0f, Q, 0);
                ribbon(add, m, P, Q, w, r, g, b, a);
            }
        }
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
