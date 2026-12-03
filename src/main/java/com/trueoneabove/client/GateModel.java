package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The Gate's holy sword as a real 3D model: a long blade with a raised spine near the tip and a fuller between two
 * rails below its shoulder, a crossguard of two tiers (prongs hanging from the upper bar, two long bars with knobs
 * around a diamond), a ridged grip and a round pommel. Light gold, white-hot towards the tip. The same model is
 * every sword the Gate throws (a lighter version for the many, the full one up close) and, a hundred blocks long,
 * the last sword; far away the swords are its sprite, painted from this model.
 *
 * Shading is done here: a sun, the camera's own light, a rim and a glint, plus how much each part glows by itself.
 */
final class GateModel {
    private GateModel() {}

    static final int MOLTEN = 0xFFF6DC;
    /** The sun, normalised. */
    private static final float SX = 0.375f, SY = 0.85f, SZ = 0.375f;

    /** Where (as a fraction of the length from the tip) the blade ends, the lower guard's middle, the pommel's. */
    static final float BLADE_END = 0.662f, GUARD_MID = 0.77f, POMMEL_MID = 0.975f;
    /** Half the guard's thickness, as a fraction of the length. */
    static final float GUARD_TH = 0.026f;

    private static final float[] FQ, FR, FE, LQ, LR, LE, HW;
    private static final int[] FC, LC;
    private static final float[] FMIN, FMAX, LMIN, LMAX;

    static {
        FQ = floats(GateModelData.FULL_Q); FR = floats(GateModelData.FULL_R); FE = floats(GateModelData.FULL_E);
        LQ = floats(GateModelData.LOW_Q); LR = floats(GateModelData.LOW_R); LE = floats(GateModelData.LOW_E);
        FC = colours(GateModelData.FULL_RGB); LC = colours(GateModelData.LOW_RGB);
        HW = floats(GateModelData.HW);
        FMIN = new float[GateModelData.FULL_N]; FMAX = new float[GateModelData.FULL_N];
        LMIN = new float[GateModelData.LOW_N]; LMAX = new float[GateModelData.LOW_N];
        span(FQ, FMIN, FMAX);
        span(LQ, LMIN, LMAX);
    }

    private static float[] floats(String s) {
        String[] p = s.trim().split(" ");
        float[] out = new float[p.length];
        for (int i = 0; i < p.length; i++) out[i] = Float.parseFloat(p[i]);
        return out;
    }

    private static int[] colours(String s) {
        String[] p = s.trim().split(" ");
        int[] out = new int[p.length];
        for (int i = 0; i < p.length; i++) out[i] = Integer.parseInt(p[i], 16);
        return out;
    }

    private static void span(float[] q, float[] lo, float[] hi) {
        for (int i = 0; i < lo.length; i++) {
            float a = Float.MAX_VALUE, b = -Float.MAX_VALUE;
            for (int c = 0; c < 4; c++) { float s = q[i * 12 + c * 3]; a = Math.min(a, s); b = Math.max(b, s); }
            lo[i] = a; hi[i] = b;
        }
    }

    /** Half the width at s (a fraction of the length from the tip). */
    static float halfWidth(float s) { return HW[Mth.clamp(Math.round(s * (HW.length - 1)), 0, HW.length - 1)]; }

    private static final float[] A = new float[12], V = new float[12];

    /**
     * Draws the sword: its tip at (tx, ty, tz), d running from the tip to the pommel, w across the blade, k through
     * it (all unit vectors), len long. Only what lies within {@code top} of the tip (a fraction, 1 = all of it); the
     * cut edge glows molten.
     */
    static void draw(VertexConsumer vc, Matrix4f m, boolean full, float tx, float ty, float tz,
                     float dx, float dy, float dz, float wx, float wy, float wz, float kx, float ky, float kz,
                     float len, float top) {
        float[] q = full ? FQ : LQ, r = full ? FR : LR, e = full ? FE : LE, lo = full ? FMIN : LMIN, hi = full ? FMAX : LMAX;
        int[] col = full ? FC : LC;
        int n = lo.length;
        boolean cut = top < 0.9999f;
        float molten = 0.012f;
        float ux = dx * len, uy = dy * len, uz = dz * len, vx = wx * len, vy = wy * len, vz = wz * len;
        float px = kx * len, py = ky * len, pz = kz * len;
        for (int i = 0; i < n; i++) {
            if (cut && lo[i] > top) continue;
            int b = i * 12;
            System.arraycopy(q, b, V, 0, 12);
            if (cut && hi[i] > top) clip(top);
            for (int c = 0; c < 4; c++) {
                float s = V[c * 3], w = V[c * 3 + 1], k = V[c * 3 + 2];
                A[c * 3] = tx + ux * s + vx * w + px * k;
                A[c * 3 + 1] = ty + uy * s + vy * w + py * k;
                A[c * 3 + 2] = tz + uz * s + vz * w + pz * k;
            }
            float rs = r[i * 3], rw = r[i * 3 + 1];
            float cx = tx + ux * rs + vx * rw, cy = ty + uy * rs + vy * rw, cz = tz + uz * rs + vz * rw;
            boolean hot = cut && hi[i] > top - molten;
            face(vc, m, A, cx, cy, cz, hot ? MOLTEN : col[i], e[i]);
        }
    }

    /** Pulls the corners past s = top back along the quad's edges to s = top. */
    private static void clip(float top) {
        for (int c = 0; c < 4; c++) {
            float s = V[c * 3];
            if (s <= top) continue;
            int in = -1;
            for (int o : new int[] {(c + 1) & 3, (c + 3) & 3}) {
                if (q(o) <= top) { in = o; break; }
            }
            if (in < 0) { V[c * 3] = top; continue; }
            float si = q(in), t = (top - si) / (s - si);
            V[c * 3] = top;
            V[c * 3 + 1] = V[in * 3 + 1] + (V[c * 3 + 1] - V[in * 3 + 1]) * t;
            V[c * 3 + 2] = V[in * 3 + 2] + (V[c * 3 + 2] - V[in * 3 + 2]) * t;
        }
    }

    private static float q(int c) { return V[c * 3]; }

    /** One flat-shaded quad (corners in p[0..11]), its normal turned away from (cx, cy, cz). */
    static void face(VertexConsumer vc, Matrix4f m, float[] p, float cx, float cy, float cz, int rgb, float emit) {
        float x0 = p[0], y0 = p[1], z0 = p[2], x1 = p[3], y1 = p[4], z1 = p[5];
        float x2 = p[6], y2 = p[7], z2 = p[8], x3 = p[9], y3 = p[10], z3 = p[11];
        float ax = x2 - x0, ay = y2 - y0, az = z2 - z0, bx = x3 - x1, by = y3 - y1, bz = z3 - z1;
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float nl = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1.0E-9f) return;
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
            float lit = Mth.clamp(0.42f + emit * 0.5f + 0.38f * ndl + 0.3f * Math.max(0f, ndv), 0f, 1.1f);
            float f = 1f - Math.min(1f, Math.abs(ndv)), f2 = f * f, rim = f2 * f2 * 0.25f;
            float hx = SX + vx, hy = SY + vy, hz = SZ + vz, hl = Mth.sqrt(hx * hx + hy * hy + hz * hz) + 1.0E-4f;
            float sp = Math.max(0f, (nx * hx + ny * hy + nz * hz) / hl), sp2 = sp * sp, sp4 = sp2 * sp2, sp8 = sp4 * sp4;
            float spec = sp8 * sp8 * sp2 * 0.45f; // ^18
            r = Math.min(1f, br * lit + rim + spec);
            g = Math.min(1f, bg * lit + rim * 0.95f + spec);
            b = Math.min(1f, bb * lit + rim * 0.8f + spec * 0.9f);
        }
        vc.vertex(m, x0, y0, z0).color(r, g, b, 1f).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, 1f).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, 1f).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, 1f).endVertex();
    }
}
