package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Drawing helpers for the abilities (the Gate's sprite sheet, textures/fx/gate.png, drawn additively). */
final class Draw {
    private Draw() {}

    static final float T = 1f / 1024f, C128 = 127f * T;
    static final float GLOW_U = 512.5f * T, FLARE_U = 640.5f * T, RING_U = 768.5f * T, SMOKE_U = 896.5f * T, ROW0_V = 0.5f * T;
    static final float SPARK_U0 = 512.5f * T, SPARK_U1 = 543.5f * T, SPARK_V0 = 128.5f * T, SPARK_V1 = 255.5f * T;
    static final float BEAM_U0 = 32.5f * T, BEAM_U1 = 95.5f * T, BEAM_V0 = 768.5f * T, BEAM_V1 = 1023.5f * T;
    static final float DIAL_U0 = 768.5f * T, DIAL_U1 = 1023.5f * T, DIAL_V0 = 768.5f * T, DIAL_V1 = 1023.5f * T;

    /** Camera right / up / look (set by axes() once a frame). */
    static float rx, ry, rz, ux, uy, uz, lx, ly, lz;

    static void axes(Camera cam) {
        Vector3f lk = cam.getLookVector(), lf = cam.getLeftVector(), up = cam.getUpVector();
        rx = -lf.x(); ry = -lf.y(); rz = -lf.z();
        ux = up.x(); uy = up.y(); uz = up.z();
        lx = lk.x(); ly = lk.y(); lz = lk.z();
    }

    /** A quad centred on (cx, cy, cz) spanning ±a and ±b; b points at the top of the sprite. */
    static void quad(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz,
                     float ax, float ay, float az, float bx, float by, float bz,
                     float u0, float v0, float u1, float v1, float r, float g, float b, float a) {
        vc.vertex(m, cx - ax - bx, cy - ay - by, cz - az - bz).color(r, g, b, a).uv(u0, v1).endVertex();
        vc.vertex(m, cx + ax - bx, cy + ay - by, cz + az - bz).color(r, g, b, a).uv(u1, v1).endVertex();
        vc.vertex(m, cx + ax + bx, cy + ay + by, cz + az + bz).color(r, g, b, a).uv(u1, v0).endVertex();
        vc.vertex(m, cx - ax + bx, cy - ay + by, cz - az + bz).color(r, g, b, a).uv(u0, v0).endVertex();
    }

    static void billboard(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz, float s,
                          float u0, float v0, float u1, float v1, float r, float g, float b, float a) {
        quad(vc, m, cx, cy, cz, rx * s, ry * s, rz * s, ux * s, uy * s, uz * s, u0, v0, u1, v1, r, g, b, a);
    }

    static void glow(VertexConsumer vc, Matrix4f m, float x, float y, float z, float s, float r, float g, float b, float a) {
        if (a <= 0.004f) return;
        billboard(vc, m, x, y, z, s, GLOW_U, ROW0_V, GLOW_U + C128, ROW0_V + C128, r, g, b, a);
        // a big glow gets a second, wider and fainter halo: the soft bloom round bright things (skipped on phones)
        if (s >= 3f && a > 0.12f && !com.trueoneabove.Platform.ANDROID) {
            billboard(vc, m, x, y, z, s * 1.9f, GLOW_U, ROW0_V, GLOW_U + C128, ROW0_V + C128, r, g, b, a * 0.22f);
        }
    }

    static void flare(VertexConsumer vc, Matrix4f m, float x, float y, float z, float s, float r, float g, float b, float a) {
        if (a <= 0.004f) return;
        billboard(vc, m, x, y, z, s, FLARE_U, ROW0_V, FLARE_U + C128, ROW0_V + C128, r, g, b, a);
        // a bright flare also throws a thin anamorphic streak sideways, like a lens (cheap: the quad is hair-thin)
        if (s >= 0.8f && a > 0.1f) {
            float w = s * 5.5f, h = s * 0.1f;
            quad(vc, m, x, y, z, rx * w, ry * w, rz * w, ux * h, uy * h, uz * h,
                    GLOW_U, ROW0_V, GLOW_U + C128, ROW0_V + C128, r, g, b, a * 0.55f);
        }
    }

    /** A sprite lying in the plane at right angles to the unit normal n, turned by spin. */
    static void facing(VertexConsumer vc, Matrix4f m, float x, float y, float z, float nx, float ny, float nz, float size, float spin,
                       float u0, float v0, float u1, float v1, float r, float g, float b, float a) {
        if (a <= 0.004f) return;
        // any vector not along n, crossed twice, gives the plane's axes
        float hx = Math.abs(ny) < 0.9f ? 0f : 1f, hy = Math.abs(ny) < 0.9f ? 1f : 0f;
        float ex = hy * nz, ey = -hx * nz, ez = hx * ny - hy * nx;
        float el = Mth.sqrt(ex * ex + ey * ey + ez * ez);
        ex /= el; ey /= el; ez /= el;
        float fx = ny * ez - nz * ey, fy = nz * ex - nx * ez, fz = nx * ey - ny * ex;
        float c = Mth.cos(spin) * size, s = Mth.sin(spin) * size;
        quad(vc, m, x, y, z, ex * c + fx * s, ey * c + fy * s, ez * c + fz * s,
                -ex * s + fx * c, -ey * s + fy * c, -ez * s + fz * c, u0, v0, u1, v1, r, g, b, a);
    }

    static void ring(VertexConsumer vc, Matrix4f m, float x, float y, float z, float nx, float ny, float nz, float size, float spin,
                     float r, float g, float b, float a) {
        facing(vc, m, x, y, z, nx, ny, nz, size, spin, RING_U, ROW0_V, RING_U + C128, ROW0_V + C128, r, g, b, a);
    }

    /** A line from p to q, w wide, turned to face the camera (p and q relative to the camera). */
    static void line(VertexConsumer vc, Matrix4f m, float px, float py, float pz, float qx, float qy, float qz, float w,
                     float r, float g, float b, float a) {
        if (a <= 0.004f) return;
        float dx = qx - px, dy = qy - py, dz = qz - pz;
        float mx = (px + qx) * 0.5f, my = (py + qy) * 0.5f, mz = (pz + qz) * 0.5f;
        float sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
        float sl = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1.0E-5f) return;
        float k = w * 0.5f / sl;
        sx *= k; sy *= k; sz *= k;
        quad(vc, m, mx, my, mz, sx, sy, sz, dx * 0.5f, dy * 0.5f, dz * 0.5f, BEAM_U0, BEAM_V0, BEAM_U1, BEAM_V1, r, g, b, a);
    }

    /** A solid ball (POSITION_COLOR quads, for FxRenderTypes.CORE), centred relative to the camera. */
    static void ball(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz, float r, float cr, float cg, float cb) {
        final int st = 8, sl = 12;
        for (int i = 0; i < st; i++) {
            float p0 = Mth.PI * i / st, p1 = Mth.PI * (i + 1) / st;
            float y0 = Mth.cos(p0) * r, y1 = Mth.cos(p1) * r, s0 = Mth.sin(p0) * r, s1 = Mth.sin(p1) * r;
            for (int j = 0; j < sl; j++) {
                float t0 = Mth.TWO_PI * j / sl, t1 = Mth.TWO_PI * (j + 1) / sl;
                float c0 = Mth.cos(t0), n0 = Mth.sin(t0), c1 = Mth.cos(t1), n1 = Mth.sin(t1);
                vc.vertex(m, cx + s0 * c0, cy + y0, cz + s0 * n0).color(cr, cg, cb, 1f).endVertex();
                vc.vertex(m, cx + s0 * c1, cy + y0, cz + s0 * n1).color(cr, cg, cb, 1f).endVertex();
                vc.vertex(m, cx + s1 * c1, cy + y1, cz + s1 * n1).color(cr, cg, cb, 1f).endVertex();
                vc.vertex(m, cx + s1 * c0, cy + y1, cz + s1 * n0).color(cr, cg, cb, 1f).endVertex();
            }
        }
    }

    /**
     * Streaks of light thrown out of a point (relative to the camera): u runs 0..1 as they fly out to reach, the tails
     * trailing at a fraction of the head's distance; up limits them to the upper half-sphere.
     */
    static void streaks(VertexConsumer vc, Matrix4f m, float x, float y, float z, int count, float reach, float u, float w, boolean up,
                        long seed, float r, float g, float b, float a) {
        if (u <= 0f || u >= 1f || a <= 0.004f) return;
        if (com.trueoneabove.Platform.ANDROID) count = (count + 1) / 2;
        float e = 1f - (1f - u) * (1f - u) * (1f - u);
        float fade = a * (1f - u * u);
        for (int i = 0; i < count; i++) {
            float th = hash(seed + i * 3L) * Mth.TWO_PI, vy = hash(seed + i * 3L + 1L) * 2f - 1f;
            if (up) vy = Math.abs(vy) * 0.9f + 0.05f;
            float hr = Mth.sqrt(Math.max(0f, 1f - vy * vy));
            float len = reach * (0.45f + 0.55f * hash(seed + i * 3L + 2L));
            float head = len * e, tail = head * (0.55f + 0.4f * u);
            float dx = Mth.cos(th) * hr, dz = Mth.sin(th) * hr;
            line(vc, m, x + dx * tail, y + vy * tail, z + dz * tail, x + dx * head, y + vy * head, z + dz * head, w * (1f - 0.5f * u), r, g, b, fade);
        }
    }

    /** A jagged bolt from p to q (relative to the camera): segs kinks of up to jitter blocks, a white core in a coloured glow. */
    static void bolt(VertexConsumer vc, Matrix4f m, float px, float py, float pz, float qx, float qy, float qz, int segs, float jitter,
                     long seed, float w, float r, float g, float b, float a) {
        if (a <= 0.004f) return;
        float ax = px, ay = py, az = pz;
        for (int k = 1; k <= segs; k++) {
            float u = k / (float) segs;
            float j = k == segs ? 0f : jitter;
            float bx = px + (qx - px) * u + (hash(seed + k * 3L) - 0.5f) * 2f * j;
            float by = py + (qy - py) * u + (hash(seed + k * 3L + 1L) - 0.5f) * 2f * j;
            float bz = pz + (qz - pz) * u + (hash(seed + k * 3L + 2L) - 0.5f) * 2f * j;
            line(vc, m, ax, ay, az, bx, by, bz, w * 0.35f, 1f, 1f, 1f, a);
            line(vc, m, ax, ay, az, bx, by, bz, w, r, g, b, a * 0.55f);
            ax = bx; ay = by; az = bz;
        }
    }

    static VertexConsumer gw() { return com.trueoneabove.client.FxBuffers.get().getBuffer(com.trueoneabove.client.FxRenderTypes.GW_ADD); }

    // ---- God Wand's effect atlas (textures/fx/gw_vfx.png, drawn through FxRenderTypes.GW_ADD)

    private static final float[] GW_BOLT_U = {525f, 650f, 785f, 910f}, GW_BOLT_W = {100f, 110f, 85f, 95f};
    private static final float[] GW_PUFF_U = {10f, 265f, 530f, 790f}, GW_PUFF_W = {230f, 225f, 210f, 205f};

    /** One of God Wand's four smoke puffs, facing the camera (size = half-width). */
    static void gwPuff(VertexConsumer vc, Matrix4f m, float x, float y, float z, float size, int variant, float r, float g, float b, float a) {
        if (a <= 0.004f || size <= 0.01f) return;
        int k = variant & 3;
        billboard(vc, m, x, y, z, size, GW_PUFF_U[k] * T, 270f * T, (GW_PUFF_U[k] + GW_PUFF_W[k]) * T, 495f * T, r, g, b, a);
    }

    /** One of God Wand's four jagged lightning columns standing from (x, y, z) up by height, turned to the camera. */
    static void gwBolt(VertexConsumer vc, Matrix4f m, float x, float y, float z, float height, float width, int variant,
                       float r, float g, float b, float a) {
        if (a <= 0.004f || height <= 0.01f) return;
        int k = variant & 3;
        float hl = Mth.sqrt(rx * rx + rz * rz);
        if (hl < 1.0E-3f) return;
        float hx = rx / hl * width, hz = rz / hl * width;
        quad(vc, m, x, y + height * 0.5f, z, hx, 0f, hz, 0f, height * 0.5f, 0f,
                GW_BOLT_U[k] * T, 2f * T, (GW_BOLT_U[k] + GW_BOLT_W[k]) * T, 255f * T, r, g, b, a);
    }

    /**
     * A burst in God Wand's own sprites: smoke puffs rolling out of a point and lightning columns standing round it.
     * u runs 0..1 over the burst, size is the reach in blocks.
     */
    static void gwBurst(VertexConsumer vc, Matrix4f m, float x, float y, float z, float size, float u, long seed,
                        float r, float g, float b, float a) {
        if (u <= 0f || u >= 1f || a <= 0.004f) return;
        int puffs = com.trueoneabove.Platform.ANDROID ? 5 : 9, bolts = com.trueoneabove.Platform.ANDROID ? 3 : 6;
        float e = 1f - (1f - u) * (1f - u) * (1f - u), fade = a * (1f - u * u);
        for (int i = 0; i < puffs; i++) {
            float th = hash(seed + i * 5L) * Mth.TWO_PI, d = size * (0.2f + 0.5f * hash(seed + i * 5L + 1L)) * e;
            float dy = (hash(seed + i * 5L + 2L) - 0.3f) * size * 0.35f * e;
            gwPuff(vc, m, x + Mth.cos(th) * d, y + dy, z + Mth.sin(th) * d, size * (0.12f + 0.2f * e) * (0.7f + 0.6f * hash(seed + i * 5L + 3L)),
                    (int) (hash(seed + i * 5L + 4L) * 4f), r, g, b, fade * 0.7f);
        }
        for (int i = 0; i < bolts; i++) {
            float th = hash(seed + 77L + i * 3L) * Mth.TWO_PI, d = size * (0.1f + 0.45f * hash(seed + 78L + i * 3L)) * e;
            float flick = hash(seed + (long) (u * 40f) * 13L + i) > 0.35f ? 1f : 0.25f;
            gwBolt(vc, m, x + Mth.cos(th) * d, y, z + Mth.sin(th) * d, size * (0.5f + 0.6f * hash(seed + 79L + i * 3L)), size * 0.06f,
                    i, 1f, 1f, 1f, fade * flick);
            gwBolt(vc, m, x + Mth.cos(th) * d, y, z + Mth.sin(th) * d, size * (0.5f + 0.6f * hash(seed + 79L + i * 3L)), size * 0.09f,
                    i, r, g, b, fade * 0.6f * flick);
        }
    }

    static float hash(long v) {
        v ^= v >>> 33;
        v *= 0xff51afd7ed558ccdL;
        v ^= v >>> 33;
        v *= 0xc4ceb9fe1a85ec53L;
        v ^= v >>> 33;
        return (v >>> 40) / (float) (1L << 24);
    }
}
