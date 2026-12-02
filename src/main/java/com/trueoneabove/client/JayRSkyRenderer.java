package com.trueoneabove.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * JayRSky's sky, themed on Atlas Client: a deep teal-and-indigo gradient behind the JayRSky emblem (the striped
 * circle, slowly turning), a wireframe globe,
 * aurora curtains, a keystrokes/CPS HUD panel, a chunk-border grid in the void below and the JAYRSKY title.
 * The gradient, stars and grid never change, so they live in one GPU buffer; only ~700 quads are rebuilt a frame.
 */
public final class JayRSkyRenderer {
    private JayRSkyRenderer() {}

    private static final ResourceLocation EMBLEM = new ResourceLocation("trueoneabove", "textures/environment/jayrsky_circle.png");
    private static final float EMBLEM_YAW = 200f, EMBLEM_EL = 24f, EMBLEM_SIZE = 30f;

    private static VertexBuffer statik;
    private static int statikQuality = -1;

    private static BufferBuilder B;
    private static Matrix4f M;

    private static void v(float x, float y, float z, float r, float g, float b, float a) {
        B.vertex(M, x, y, z).color(r, g, b, a).endVertex();
    }

    private static float hash(int n) {
        n = (n << 13) ^ n;
        return 1f - ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7fffffff) / 1073741824f;
    }

    // ------------------------------------------------------------------ directions & billboards

    private static final float[] D = new float[3], RT = new float[3], UP = new float[3];

    private static void dir(float yawDeg, float elevDeg) {
        float y = yawDeg * Mth.DEG_TO_RAD, e = elevDeg * Mth.DEG_TO_RAD;
        D[0] = Mth.cos(e) * Mth.sin(y); D[1] = Mth.sin(e); D[2] = -Mth.cos(e) * Mth.cos(y);
    }

    /** Basis for a panel at D facing the viewer: RT = screen right, UP = screen up. */
    private static void basis() {
        float rx = -D[2], rz = D[0];
        float l = Mth.sqrt(rx * rx + rz * rz) + 1e-6f;
        RT[0] = rx / l; RT[1] = 0f; RT[2] = rz / l;
        UP[0] = RT[1] * D[2] - RT[2] * D[1];
        UP[1] = RT[2] * D[0] - RT[0] * D[2];
        UP[2] = RT[0] * D[1] - RT[1] * D[0];
    }

    /** Axis-aligned rectangle on the current panel (u right, v up, panel centre at dist along D). */
    private static void rect(float dist, float u0, float v0, float u1, float v1, float r, float g, float b, float a) {
        float cx = D[0] * dist, cy = D[1] * dist, cz = D[2] * dist;
        v(cx + RT[0] * u0 + UP[0] * v0, cy + RT[1] * u0 + UP[1] * v0, cz + RT[2] * u0 + UP[2] * v0, r, g, b, a);
        v(cx + RT[0] * u1 + UP[0] * v0, cy + RT[1] * u1 + UP[1] * v0, cz + RT[2] * u1 + UP[2] * v0, r, g, b, a);
        v(cx + RT[0] * u1 + UP[0] * v1, cy + RT[1] * u1 + UP[1] * v1, cz + RT[2] * u1 + UP[2] * v1, r, g, b, a);
        v(cx + RT[0] * u0 + UP[0] * v1, cy + RT[1] * u0 + UP[1] * v1, cz + RT[2] * u0 + UP[2] * v1, r, g, b, a);
    }

    /** Soft round glow on the current panel: centre colour fading out at radius r1. */
    private static void glow(float dist, float r0, float r1, int seg, float r, float g, float b, float a) {
        float cx = D[0] * dist, cy = D[1] * dist, cz = D[2] * dist;
        for (int i = 0; i < seg; i++) {
            float t0 = i * Mth.TWO_PI / seg, t1 = (i + 1) * Mth.TWO_PI / seg;
            float c0 = Mth.cos(t0), s0 = Mth.sin(t0), c1 = Mth.cos(t1), s1 = Mth.sin(t1);
            v(cx + (RT[0] * c0 + UP[0] * s0) * r0, cy + (RT[1] * c0 + UP[1] * s0) * r0, cz + (RT[2] * c0 + UP[2] * s0) * r0, r, g, b, a);
            v(cx + (RT[0] * c0 + UP[0] * s0) * r1, cy + (RT[1] * c0 + UP[1] * s0) * r1, cz + (RT[2] * c0 + UP[2] * s0) * r1, r, g, b, 0f);
            v(cx + (RT[0] * c1 + UP[0] * s1) * r1, cy + (RT[1] * c1 + UP[1] * s1) * r1, cz + (RT[2] * c1 + UP[2] * s1) * r1, r, g, b, 0f);
            v(cx + (RT[0] * c1 + UP[0] * s1) * r0, cy + (RT[1] * c1 + UP[1] * s1) * r0, cz + (RT[2] * c1 + UP[2] * s1) * r0, r, g, b, a);
        }
    }

    // ------------------------------------------------------------------ 5x7 pixel font

    private static final String CHARS = "ABCDJKLMPRSWY0123456789";
    private static final String[][] GLYPHS = {
            {" ### ", "#   #", "#   #", "#####", "#   #", "#   #", "#   #"},
            {"#### ", "#   #", "#   #", "#### ", "#   #", "#   #", "#### "},
            {" ####", "#    ", "#    ", "#    ", "#    ", "#    ", " ####"},
            {"#### ", "#   #", "#   #", "#   #", "#   #", "#   #", "#### "},
            {"  ###", "   # ", "   # ", "   # ", "   # ", "#  # ", " ##  "},
            {"#   #", "#  # ", "# #  ", "##   ", "# #  ", "#  # ", "#   #"},
            {"#    ", "#    ", "#    ", "#    ", "#    ", "#    ", "#####"},
            {"#   #", "## ##", "# # #", "# # #", "#   #", "#   #", "#   #"},
            {"#### ", "#   #", "#   #", "#### ", "#    ", "#    ", "#    "},
            {"#### ", "#   #", "#   #", "#### ", "# #  ", "#  # ", "#   #"},
            {" ####", "#    ", "#    ", " ### ", "    #", "    #", "#### "},
            {"#   #", "#   #", "#   #", "# # #", "# # #", "## ##", "#   #"},
            {"#   #", "#   #", " # # ", "  #  ", "  #  ", "  #  ", "  #  "},
            {" ### ", "#   #", "#  ##", "# # #", "##  #", "#   #", " ### "},
            {"  #  ", " ##  ", "  #  ", "  #  ", "  #  ", "  #  ", " ### "},
            {" ### ", "#   #", "    #", "   # ", "  #  ", " #   ", "#####"},
            {"#### ", "    #", "    #", " ### ", "    #", "    #", "#### "},
            {"   # ", "  ## ", " # # ", "#  # ", "#####", "   # ", "   # "},
            {"#####", "#    ", "#### ", "    #", "    #", "#   #", " ### "},
            {" ### ", "#    ", "#    ", "#### ", "#   #", "#   #", " ### "},
            {"#####", "    #", "   # ", "  #  ", "  #  ", "  #  ", "  #  "},
            {" ### ", "#   #", "#   #", " ### ", "#   #", "#   #", " ### "},
            {" ### ", "#   #", "#   #", " ####", "    #", "    #", " ### "},
    };

    /** Text centred at (u, v) on the current panel; px = size of one font pixel. Runs are merged into one quad. */
    private static void text(float dist, String s, float u, float v, float px, float r, float g, float b, float a) {
        float w = s.length() * 6f * px - px;
        float x0 = u - w / 2f, top = v + 3.5f * px;
        for (int c = 0; c < s.length(); c++) {
            int gi = CHARS.indexOf(s.charAt(c));
            if (gi < 0) continue;
            String[] rows = GLYPHS[gi];
            float gx = x0 + c * 6f * px;
            for (int row = 0; row < 7; row++) {
                String line = rows[row];
                int i = 0;
                while (i < 5) {
                    if (line.charAt(i) != '#') { i++; continue; }
                    int j = i;
                    while (j < 5 && line.charAt(j) == '#') j++;
                    rect(dist, gx + i * px, top - (row + 1) * px, gx + j * px, top - row * px, r, g, b, a);
                    i = j;
                }
            }
        }
    }

    // ------------------------------------------------------------------ static layer (gradient, stars, grid)

    private static final float[] EL = {-90f, -25f, -4f, 2f, 9f, 22f, 45f, 90f};
    private static final float[][] COL = {
            {0.03f, 0.02f, 0.08f}, {0.09f, 0.05f, 0.20f}, {0.18f, 0.48f, 0.66f}, {0.18f, 0.48f, 0.66f},
            {0.15f, 0.58f, 0.68f}, {0.24f, 0.40f, 0.78f}, {0.11f, 0.07f, 0.28f}, {0.05f, 0.03f, 0.13f}};
    private static final float[] SC = new float[3];

    private static void skyCol(float elev) {
        int k = 0;
        while (k < EL.length - 2 && elev > EL[k + 1]) k++;
        float t = Fx.clamp01((elev - EL[k]) / (EL[k + 1] - EL[k]));
        t = t * t * (3f - 2f * t);
        for (int i = 0; i < 3; i++) SC[i] = Mth.lerp(t, COL[k][i], COL[k + 1][i]);
    }

    private static void buildStatic(int q) {
        if (statik != null) statik.close();
        statik = new VertexBuffer(VertexBuffer.Usage.STATIC);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        B = bb;
        M = new Matrix4f();

        int lat = q == 0 ? 14 : (q == 1 ? 20 : 26), lon = q == 0 ? 18 : (q == 1 ? 26 : 36);
        float R = 100f;
        for (int i = 0; i < lat; i++) {
            float e0 = (float) Math.toDegrees(Math.asin(-1.0 + 2.0 * i / lat));
            float e1 = (float) Math.toDegrees(Math.asin(-1.0 + 2.0 * (i + 1) / lat));
            skyCol(e0);
            float r0 = SC[0], g0 = SC[1], b0 = SC[2];
            skyCol(e1);
            float r1 = SC[0], g1 = SC[1], b1 = SC[2];
            float c0 = Mth.cos(e0 * Mth.DEG_TO_RAD), s0 = Mth.sin(e0 * Mth.DEG_TO_RAD);
            float c1 = Mth.cos(e1 * Mth.DEG_TO_RAD), s1 = Mth.sin(e1 * Mth.DEG_TO_RAD);
            for (int j = 0; j < lon; j++) {
                float a0 = j * Mth.TWO_PI / lon, a1 = (j + 1) * Mth.TWO_PI / lon;
                float x0 = Mth.sin(a0), z0 = -Mth.cos(a0), x1 = Mth.sin(a1), z1 = -Mth.cos(a1);
                v(x0 * c0 * R, s0 * R, z0 * c0 * R, r0, g0, b0, 1f);
                v(x1 * c0 * R, s0 * R, z1 * c0 * R, r0, g0, b0, 1f);
                v(x1 * c1 * R, s1 * R, z1 * c1 * R, r1, g1, b1, 1f);
                v(x0 * c1 * R, s1 * R, z0 * c1 * R, r1, g1, b1, 1f);
            }
        }

        int stars = q == 0 ? 160 : (q == 1 ? 320 : 520);
        for (int i = 0, made = 0; made < stars && i < stars * 4; i++) {
            float yaw = (hash(i * 3 + 1) * 0.5f + 0.5f) * 360f;
            float el = 28f + (hash(i * 3 + 2) * 0.5f + 0.5f) * 62f;
            if (hash(i * 3 + 3) > 0.15f + 0.85f * (el - 28f) / 62f) continue;
            made++;
            dir(yaw, el);
            basis();
            float s = 0.18f + 0.38f * Math.abs(hash(i * 7 + 5));
            float br = 0.35f + 0.65f * Math.abs(hash(i * 11 + 9)) * Fx.clamp01((el - 28f) / 20f);
            rect(95f, -s, -s, s, s, 0.85f + 0.15f * br, 0.9f, 1f, br);
        }

        // chunk-border grid stretching through the void below the islands
        float y = -32f, ext = 90f, step = 6f, w = 0.14f;
        for (float k = -ext; k <= ext + 0.01f; k += step) {
            float fade = 1f - Math.abs(k) / ext;
            float a = 0.5f * fade * fade, ac = k % 48f == 0f ? a * 1.6f : a;
            for (int half = -1; half <= 1; half += 2) {
                float e = half * ext;
                v(k - w, y, 0f, 0.35f, 0.9f, 1f, ac); v(k + w, y, 0f, 0.35f, 0.9f, 1f, ac);
                v(k + w, y, e, 0.35f, 0.9f, 1f, 0f); v(k - w, y, e, 0.35f, 0.9f, 1f, 0f);
                v(0f, y, k - w, 0.35f, 0.9f, 1f, ac); v(0f, y, k + w, 0.35f, 0.9f, 1f, ac);
                v(e, y, k + w, 0.35f, 0.9f, 1f, 0f); v(e, y, k - w, 0.35f, 0.9f, 1f, 0f);
            }
        }

        statik.bind();
        statik.upload(bb.end());
        VertexBuffer.unbind();
        statikQuality = q;
    }

    // ------------------------------------------------------------------ dynamic layers

    /** Opaque-ish things: the sun's disc and the keystrokes panel. */
    private static void alphaPass(float t, int q) {
        // keystrokes + CPS, the Atlas Client HUD, floating in the sky
        dir(32f, 21f);
        basis();
        float dist = 98f, k = 6.2f, gap = 0.9f;
        String[] keys = {"W", "A", "S", "D"};
        float[][] pos = {{0f, k + gap}, {-(k + gap), 0f}, {0f, 0f}, {k + gap, 0f}};
        int slot = (int) (t / 4f);
        for (int i = 0; i < 4; i++) {
            float press = hash(slot * 7 + i * 131) > (i == 0 ? -0.2f : 0.35f) ? 1f : 0f;
            panelKey(dist, pos[i][0], pos[i][1], k, k, press, keys[i], 0.62f);
        }
        float wide = (3f * k + 2f * gap) / 2f - gap / 2f;
        float lp = hash(slot * 13 + 7) > 0.1f ? 1f : 0f, rp = hash(slot * 17 + 3) > 0.7f ? 1f : 0f;
        panelKey(dist, -(wide + gap) / 2f, -(k + gap), wide, k * 0.8f, lp, "LMB", 0.5f);
        panelKey(dist, (wide + gap) / 2f, -(k + gap), wide, k * 0.8f, rp, "RMB", 0.5f);
        int cps = 9 + (int) (5f * (0.5f + 0.5f * Mth.sin(t * 0.035f))) + (hash((int) (t / 20f)) > 0.3f ? 1 : 0);
        panelKey(dist, 0f, -2f * (k + gap) + 0.6f, 3f * k + 2f * gap, k * 0.7f, 0f, cps + " CPS", 0.45f);
    }

    private static void panelKey(float dist, float u, float v, float w, float h, float press, String label, float px) {
        float x0 = u - w / 2f, x1 = u + w / 2f, y0 = v - h / 2f, y1 = v + h / 2f, b = 0.28f;
        rect(dist, x0, y0, x1, y1, 0.04f + 0.42f * press, 0.03f + 0.47f * press, 0.12f + 0.88f * press, 0.6f + 0.3f * press);
        rect(dist, x0, y1 - b, x1, y1, 1f, 1f, 1f, 0.7f);
        rect(dist, x0, y0, x1, y0 + b, 1f, 1f, 1f, 0.35f);
        rect(dist, x0, y0 + b, x0 + b, y1 - b, 1f, 1f, 1f, 0.5f);
        rect(dist, x1 - b, y0 + b, x1, y1 - b, 1f, 1f, 1f, 0.5f);
        float tc = press > 0.5f ? 0.05f : 1f;
        text(dist - 0.05f, label, u, v, px, tc, tc, tc + (press > 0.5f ? 0.1f : 0f), 1f);
    }

    /** Additive light: sun glow, aurora, the Atlas globe, the title. */
    /** Teal halo behind the emblem and a glowing horizon line beneath it. */
    private static void emblemGlow(float t, int q) {
        dir(EMBLEM_YAW, EMBLEM_EL);
        basis();
        float pulse = 0.85f + 0.15f * Mth.sin(t * 0.04f);
        glow(101f, EMBLEM_SIZE * 0.8f, EMBLEM_SIZE * 1.55f, 32, 0.15f, 0.65f, 0.72f, 0.45f * pulse);
        if (q > 0) glow(101f, EMBLEM_SIZE, EMBLEM_SIZE * 2.4f, 32, 0.32f, 0.45f, 0.85f, 0.18f * pulse);
        dir(EMBLEM_YAW, 0.5f);
        basis();
        float cx = D[0] * 95f, cy = D[1] * 95f, cz = D[2] * 95f;
        for (int side = -1; side <= 1; side += 2) {
            float ex = cx + RT[0] * 80f * side, ez = cz + RT[2] * 80f * side;
            v(cx, cy - 0.6f, cz, 0.35f, 0.85f, 0.95f, 0.5f);
            v(cx, cy + 0.6f, cz, 0.35f, 0.85f, 0.95f, 0.5f);
            v(ex, cy + 0.2f, ez, 0.35f, 0.85f, 0.95f, 0f);
            v(ex, cy - 0.2f, ez, 0.35f, 0.85f, 0.95f, 0f);
        }
    }

    /** The JayRSky emblem, slowly turning. */
    private static void emblem(float t) {
        dir(EMBLEM_YAW, EMBLEM_EL);
        basis();
        float a = t * 0.0012f, co = Mth.cos(a) * EMBLEM_SIZE, si = Mth.sin(a) * EMBLEM_SIZE;
        float cx = D[0] * 100f, cy = D[1] * 100f, cz = D[2] * 100f;
        float[][] corner = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};
        for (float[] cn : corner) {
            float u = cn[0] * co - cn[1] * si, w = cn[0] * si + cn[1] * co;
            B.vertex(M, cx + RT[0] * u + UP[0] * w, cy + RT[1] * u + UP[1] * w, cz + RT[2] * u + UP[2] * w)
                    .uv(cn[2], cn[3]).color(1f, 1f, 1f, 1f).endVertex();
        }
    }

    private static void addPass(float t, int q) {

        // aurora curtains
        int bands = q == 0 ? 1 : (q == 1 ? 2 : 3);
        int segs = q == 0 ? 24 : (q == 1 ? 40 : 60);
        for (int bnd = 0; bnd < bands; bnd++) {
            float baseYaw = 250f + bnd * 55f;
            float px = 0, py = 0, pz = 0, ptx = 0, pty = 0, ptz = 0, pa = 0, pr = 0, pg = 0, pb = 0;
            for (int i = 0; i <= segs; i++) {
                float f = i / (float) segs;
                float yaw = baseYaw + f * 140f + 6f * Mth.sin(t * 0.006f + bnd);
                float el = 46f + bnd * 7f + 7f * Mth.sin(f * 9f + t * 0.012f + bnd * 2f);
                float h = 10f + 5f * Mth.sin(f * 13f - t * 0.02f);
                dir(yaw, el);
                float bx = D[0] * 92f, by = D[1] * 92f, bz = D[2] * 92f;
                dir(yaw, el + h);
                float tx = D[0] * 92f, ty = D[1] * 92f, tz = D[2] * 92f;
                float a = 0.30f * Mth.sin(f * Mth.PI) * (0.65f + 0.35f * Mth.sin(t * 0.03f + f * 20f + bnd));
                float cr = Mth.lerp(f, 0.13f, 0.40f), cg = Mth.lerp(f, 0.75f, 0.45f), cb = Mth.lerp(f, 0.75f, 0.95f);
                if (i > 0) {
                    v(px, py, pz, pr, pg, pb, pa);
                    v(bx, by, bz, cr, cg, cb, a);
                    v(tx, ty, tz, cr, cg, cb, 0f);
                    v(ptx, pty, ptz, pr, pg, pb, 0f);
                }
                px = bx; py = by; pz = bz; ptx = tx; pty = ty; ptz = tz; pa = a; pr = cr; pg = cg; pb = cb;
            }
        }

        // Atlas: a turning wireframe globe with a golden orbit
        dir(-38f, 30f);
        basis();
        float gd = 104f, gR = 12.5f;
        float gx = D[0] * gd, gy = D[1] * gd, gz = D[2] * gd;
        glow(gd + 2f, 0f, gR * 1.15f, 28, 0.15f, 0.45f, 1f, 0.5f);
        glow(gd + 2f, gR, gR * 2.4f, 28, 0.35f, 0.75f, 1f, 0.18f);
        float spin = t * 0.004f;
        int seg = q == 0 ? 28 : (q == 1 ? 36 : 48);
        int lats = q == 0 ? 3 : 5, lons = q == 0 ? 4 : (q == 1 ? 6 : 8);
        for (int i = 0; i < lats; i++) {
            float la = Mth.lerp((i + 1f) / (lats + 1f), -1.2f, 1.2f);
            ring(gx, gy + gR * Mth.sin(la), gz, 1f, 0f, 0f, 0f, 0f, 1f, gR * Mth.cos(la), 0.12f, seg, 0.55f, 0.9f, 1f, 0.8f);
        }
        for (int i = 0; i < lons; i++) {
            float ph = spin + i * Mth.PI / lons;
            ring(gx, gy, gz, Mth.cos(ph), 0f, Mth.sin(ph), 0f, 1f, 0f, gR, 0.12f, seg, 0.55f, 0.9f, 1f, 0.8f);
        }
        float tilt = 0.45f;
        ring(gx, gy, gz, Mth.cos(spin * 3f), 0f, Mth.sin(spin * 3f), -Mth.sin(spin * 3f) * Mth.sin(tilt), Mth.cos(tilt),
                Mth.cos(spin * 3f) * Mth.sin(tilt), gR * 1.6f, 0.22f, seg, 1f, 0.8f, 0.35f, 0.9f);

        // the realm's name
        dir(105f, 15f);
        basis();
        float pulse = 0.75f + 0.25f * Mth.sin(t * 0.05f);
        text(104f, "JAYRSKY", 0f, 0f, 1.55f, 0.35f, 0.85f, 0.95f, 0.85f * pulse);
        if (q > 0) text(104.5f, "JAYRSKY", 0.25f, -0.25f, 1.55f, 0.45f, 0.45f, 1f, 0.4f * pulse);
    }

    /** Thin ring around (cx,cy,cz) in the plane of axes A and B, always facing the viewer at the origin. */
    private static void ring(float cx, float cy, float cz, float ax, float ay, float az, float bx, float by, float bz,
                             float r, float w, int seg, float cr, float cg, float cb, float a) {
        float pxp = 0, pyp = 0, pzp = 0;
        for (int i = 0; i <= seg; i++) {
            float th = i * Mth.TWO_PI / seg;
            float co = Mth.cos(th), si = Mth.sin(th);
            float x = cx + (ax * co + bx * si) * r, y = cy + (ay * co + by * si) * r, z = cz + (az * co + bz * si) * r;
            if (i > 0) {
                float tx = x - pxp, ty = y - pyp, tz = z - pzp;
                float nx = ty * z - tz * y, ny = tz * x - tx * z, nz = tx * y - ty * x;
                float l = Mth.sqrt(nx * nx + ny * ny + nz * nz) + 1e-6f;
                nx = nx / l * w; ny = ny / l * w; nz = nz / l * w;
                v(pxp - nx, pyp - ny, pzp - nz, cr, cg, cb, a);
                v(pxp + nx, pyp + ny, pzp + nz, cr, cg, cb, a);
                v(x + nx, y + ny, z + nz, cr, cg, cb, a);
                v(x - nx, y - ny, z - nz, cr, cg, cb, a);
            }
            pxp = x; pyp = y; pzp = z;
        }
    }

    public static void render(PoseStack ps, Matrix4f projection, float t) {
        // the configured quality, not the adaptive one: rebuilding the sky's buffer whenever the frame rate dips
        // would itself cause a hitch
        int q = Mth.clamp(com.trueoneabove.TOAConfig.QUALITY.get(), 0, 2);
        if (statik == null || statikQuality != q) buildStatic(q);

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        Matrix4f pose = ps.last().pose();
        statik.bind();
        statik.drawWithShader(pose, projection, GameRenderer.getPositionColorShader());
        VertexBuffer.unbind();

        B = Tesselator.getInstance().getBuilder();
        M = pose;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        B.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        emblemGlow(t, q);
        BufferUploader.drawWithShader(B.end());

        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, EMBLEM);
        B.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        emblem(t);
        BufferUploader.drawWithShader(B.end());

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        B.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        alphaPass(t, q);
        BufferUploader.drawWithShader(B.end());

        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        B.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        addPass(t, q);
        BufferUploader.drawWithShader(B.end());

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        B = null;
        M = null;
    }
}
