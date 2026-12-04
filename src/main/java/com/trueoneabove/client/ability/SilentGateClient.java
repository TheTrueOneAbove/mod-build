package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trueoneabove.Packets;
import com.trueoneabove.ability.SilentGate;
import com.trueoneabove.client.Fx;
import com.trueoneabove.client.FxRenderTypes;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Silent Gate on this client: the circle at the caster's feet, the circles writing themselves across the sky, the
 * slit of light, the gate coming down and opening, the beams, and the gate going back up into the sky.
 */
final class SilentGateClient extends Part {
    private static final float CR = 1f, CG = 0.93f, CB = 0.72f;
    private static final float BR = 0.82f, BG = 0.9f, BB = 1f;

    private static final class Shot {
        final int circle, start;
        final boolean heavy;
        final float x, y, z;

        Shot(int circle, boolean heavy, float x, float y, float z, int start) {
            this.circle = circle; this.heavy = heavy; this.x = x; this.y = y; this.z = z; this.start = start;
        }
    }

    private static final class Cast {
        final float x, y, z, yaw;
        final long seed;
        final int start, n;
        int commandAt = -1, endAt = -1;
        final float[] cx, cy, cz, cr, born;
        final int[] fired;
        final List<Shot> shots = new ArrayList<>();

        Cast(Vec3 anchor, float yaw, long seed, int start) {
            this.x = (float) anchor.x; this.y = (float) anchor.y; this.z = (float) anchor.z; this.yaw = yaw; this.seed = seed;
            this.start = start;
            n = SilentGate.CIRCLES;
            cx = new float[n]; cy = new float[n]; cz = new float[n]; cr = new float[n]; born = new float[n]; fired = new int[n];
            for (int i = 0; i < n; i++) {
                Vec3 c = SilentGate.circle(anchor, yaw, seed, i, n);
                cx[i] = (float) c.x; cy[i] = (float) c.y; cz[i] = (float) c.z;
                cr[i] = (float) SilentGate.circleRadius(seed, i);
                born[i] = (float) SilentGate.circleBorn(seed, i, n);
                fired[i] = -100;
            }
        }
    }

    private final Map<Integer, Cast> casts = new HashMap<>();

    private static int now() { return AbilityClient.tick; }

    @Override
    public void fx(Packets.AbilityFx m) {
        int t = now();
        Cast c = casts.get(m.entity);
        switch (m.kind) {
            case SilentGate.FX_START -> {
                Vec3 gc = new Vec3(m.x, m.y, m.z);
                AbilityClient.rumble(gc, 0.4f, 260f, SilentGate.DESCENT_START, SilentGate.SHOCK - SilentGate.DESCENT_START);
                AbilityClient.punch(gc, 1.4f, 0.6f, 320f, SilentGate.SHOCK, 1f, 0.95f, 0.8f);
                AbilityClient.rumble(gc, 0.7f, 300f, SilentGate.SHOCK, 90);
                if (m.f.length >= 1 && m.l.length >= 1) casts.put(m.entity, new Cast(new Vec3(m.x, m.y, m.z), m.f[0], m.l[0], t));
            }
            case SilentGate.FX_COMMAND -> { if (c != null) c.commandAt = t; }
            case SilentGate.FX_END -> { if (c != null) c.endAt = t; }
            case SilentGate.FX_CANCEL -> casts.remove(m.entity);
            case SilentGate.FX_SHOTS -> {
                if (c == null) return;
                if (c.commandAt < 0) c.commandAt = t;
                for (int i = 0; i < m.n.length && i * 3 + 2 < m.f.length; i++) {
                    int id = m.n[i] & (SilentGate.HEAVY_FLAG - 1);
                    if (id < 0 || id >= c.n) continue;
                    c.shots.add(new Shot(id, (m.n[i] & SilentGate.HEAVY_FLAG) != 0, m.f[i * 3], m.f[i * 3 + 1], m.f[i * 3 + 2], t));
                    c.fired[id] = t;
                }
            }
            default -> { }
        }
    }

    @Override
    public void tick(Minecraft mc) {
        int t = now();
        casts.values().removeIf(c -> (c.endAt >= 0 && t - c.endAt > SilentGate.ENDING + 4) || t - c.start > 2400);
        for (Cast c : casts.values()) c.shots.removeIf(s -> t - s.start > SilentGate.BEAM_TICKS + 8);
        if (mc.player != null) {
            Cast mine = casts.get(mc.player.getId());
            if (mine != null && mine.commandAt < 0) mc.player.setDeltaMovement(Vec3.ZERO);
        }
    }

    @Override
    public boolean active() { return !casts.isEmpty(); }

    @Override
    public void clear() { casts.clear(); }

    // ------------------------------------------------------------------ light

    @Override
    public void render(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Draw.axes(cam);
        Vec3 cp = cam.getPosition();
        Matrix4f m = ps.last().pose();
        VertexConsumer add = buf.getBuffer(FxRenderTypes.GATE_ADD);
        float t = now() + pt;
        for (Cast c : casts.values()) draw(add, m, cp, c, t);
    }

    private static void dial(VertexConsumer add, Matrix4f m, float x, float y, float z, float nx, float ny, float nz, float size, float spin,
                             float r, float g, float b, float a) {
        Draw.facing(add, m, x, y, z, nx, ny, nz, size, spin, Draw.DIAL_U0, Draw.DIAL_V0, Draw.DIAL_U1, Draw.DIAL_V1, r, g, b, a);
    }

    private static void draw(VertexConsumer add, Matrix4f m, Vec3 cp, Cast c, float t) {
        float a = t - c.start;
        float e = c.endAt >= 0 ? t - c.endAt : -1f;
        float b = c.commandAt >= 0 ? t - c.commandAt : -1f;
        float unwrite = e < 0f ? 1f : 1f - Fx.smooth((e - 178f) / 60f);
        float ox = (float) cp.x, oy = (float) cp.y, oz = (float) cp.z;
        float ax = c.x - ox, ay = c.y - oy + 0.08f, az = c.z - oz;
        // the circle at the caster's feet, writing itself out
        float feet = Fx.smooth(a / 70f) * (e < 0f ? 1f : 1f - Fx.smooth(e / 70f));
        if (feet > 0f) {
            dial(add, m, ax, ay, az, 0f, 1f, 0f, 8f * (0.6f + 0.4f * feet), a * 0.01f, CR, CG, CB, 0.85f * feet);
            Draw.ring(add, m, ax, ay, az, 0f, 1f, 0f, 9.2f, -a * 0.015f, CR, CG, CB, 0.7f * feet);
            Draw.glow(add, m, ax, ay + 1f, az, 4f, CR, CG, CB, 0.3f * feet);
        }
        // the circles in the sky
        for (int i = 0; i < c.n; i++) {
            float form = Fx.smooth((a - c.born[i]) / 18f) * unwrite;
            if (form <= 0.004f) continue;
            float x = c.cx[i] - ox, y = c.cy[i] - oy, z = c.cz[i] - oz, r = c.cr[i];
            float spin = a * 0.012f * ((i & 1) == 0 ? 1f : -1f) + i;
            float flash = c.fired[i] > -100 ? Math.max(0f, 1f - (t - c.fired[i]) / 12f) : 0f;
            dial(add, m, x, y, z, 0f, 1f, 0f, r * (0.7f + 0.3f * form), spin, CR, CG, CB, 0.75f * form + 0.25f * flash);
            Draw.ring(add, m, x, y, z, 0f, 1f, 0f, r * 1.2f, -spin * 1.3f, CR, CG, CB, 0.5f * form);
            Draw.glow(add, m, x, y, z, r * (1.2f + flash), BR, BG, BB, 0.12f * form + 0.5f * flash);
        }
        // the slit of light where the gate will come through
        if (a >= SilentGate.SLIT_START && a < SilentGate.DESCENT_START + 10) {
            float s = Fx.smooth((a - SilentGate.SLIT_START) / 16f) * (1f - Fx.smooth((a - SilentGate.DESCENT_START) / 10f));
            Vec3 g = SilentGate.gateCenter(new Vec3(c.x, c.y, c.z), c.yaw, 1.0D);
            float gx = (float) g.x - ox, gy = (float) g.y - oy, gz = (float) g.z - oz;
            float h = (float) SilentGate.GATE_H * 0.6f * s;
            Draw.line(add, m, gx, gy - h, gz, gx, gy + h, gz, 3f + 6f * s, 1f, 1f, 1f, 0.9f * s);
            Draw.glow(add, m, gx, gy, gz, 40f * s, BR, BG, BB, 0.5f * s);
        }
        if (a >= SilentGate.DESCENT_START) gate(add, m, c, a, e, ox, oy, oz);
        // beams
        if (b >= 0f) {
            for (Shot s : c.shots) {
                float u = Fx.clamp01((t - s.start) / SilentGate.BEAM_TICKS), f = 1f - u;
                float sx = c.cx[s.circle] - ox, sy = c.cy[s.circle] - oy, sz = c.cz[s.circle] - oz;
                float tx = s.x - ox, ty = s.y - oy, tz = s.z - oz;
                float w = s.heavy ? 7f : 1.4f;
                // the beam lances down in the first two ticks, then thins away
                float reach = Fx.clamp01((t - s.start) / 2f);
                float ex = Mth.lerp(reach, sx, tx), ey = Mth.lerp(reach, sy, ty), ez = Mth.lerp(reach, sz, tz);
                Draw.line(add, m, sx, sy, sz, ex, ey, ez, w * (0.4f + 0.6f * f), 1f, 1f, 1f, 0.9f * f);
                Draw.line(add, m, sx, sy, sz, ex, ey, ez, w * 3f * f, BR, BG, BB, 0.35f * f);
                if (reach >= 1f) {
                    Draw.flare(add, m, tx, ty, tz, (s.heavy ? 14f : 3f) * (0.4f + f), 1f, 1f, 1f, f);
                    Draw.gwBurst(Draw.gw(), m, tx, ty, tz, s.heavy ? 30f : 5f, u, 6601L + (long) (tx * 3f), BR, BG, BB, 0.9f);
                    Draw.ring(add, m, tx, ty, tz, 0f, 1f, 0f, (s.heavy ? 6f : 1.5f) + (s.heavy ? 20f : 5f) * u, u, BR, BG, BB, 0.8f * f);
                }
                Draw.flare(add, m, sx, sy, sz, (s.heavy ? 18f : 5f) * f, 1f, 0.97f, 0.9f, 0.8f * f);
            }
        }
    }

    private static void gate(VertexConsumer add, Matrix4f m, Cast c, float a, float e, float ox, float oy, float oz) {
        double descent = SilentGate.gateDescent(a);
        float rise = e < 0f ? 0f : Fx.smooth((e - 110f) / 90f);
        float fade = 1f - Fx.smooth((e - 150f) / 60f);
        if (e >= 0f && fade <= 0f) return;
        Vec3 g = SilentGate.gateCenter(new Vec3(c.x, c.y, c.z), c.yaw, descent + rise);
        double[] f = SilentGate.forward(c.yaw);
        float sxv = (float) -f[1], szv = (float) f[0];
        float fx = (float) f[0], fz = (float) f[1];
        float gx = (float) g.x - ox, gy = (float) g.y - oy, gz = (float) g.z - oz;
        float hw = (float) SilentGate.GATE_W * 0.5f, hh = (float) SilentGate.GATE_H * 0.5f;
        float in = Fx.smooth((a - SilentGate.DESCENT_START) / 20f) * (e < 0f ? 1f : fade);
        // its frame: pillars, lintel, base, and a great dial over the doors
        float w = 6f;
        float lx = gx - sxv * hw, lz = gz - szv * hw, rx = gx + sxv * hw, rz = gz + szv * hw;
        Draw.line(add, m, lx, gy - hh, lz, lx, gy + hh, lz, w, CR, CG, CB, 0.85f * in);
        Draw.line(add, m, rx, gy - hh, rz, rx, gy + hh, rz, w, CR, CG, CB, 0.85f * in);
        Draw.line(add, m, lx, gy + hh, lz, rx, gy + hh, rz, w * 1.4f, CR, CG, CB, 0.85f * in);
        Draw.line(add, m, lx, gy - hh, lz, rx, gy - hh, rz, w, CR, CG, CB, 0.85f * in);
        dial(add, m, gx, gy + hh * 0.55f, gz, fx, 0f, fz, hw * 0.75f, a * 0.004f, CR, CG, CB, 0.7f * in);
        Draw.ring(add, m, gx, gy + hh * 0.55f, gz, fx, 0f, fz, hw * 0.85f, -a * 0.006f, CR, CG, CB, 0.6f * in);
        // the doors: 88 wide, 176 high, parting from the middle
        float dw = 44f, dh = 176f, dBottom = gy - hh, dTop = dBottom + dh;
        float open = (float) SilentGate.gateOpen(a);
        if (e >= 0f) open *= 1f - Fx.smooth(e / 70f);
        float part = dw * open;
        for (int side = -1; side <= 1; side += 2) {
            float inner = side * part, outer = side * (part + dw);
            float ix = gx + sxv * inner, iz = gz + szv * inner, qx = gx + sxv * outer, qz = gz + szv * outer;
            Draw.line(add, m, ix, dBottom, iz, ix, dTop, iz, 3f, CR, CG, CB, 0.8f * in);
            Draw.line(add, m, qx, dBottom, qz, qx, dTop, qz, 3f, CR, CG, CB, 0.8f * in);
            Draw.line(add, m, ix, dTop, iz, qx, dTop, qz, 3f, CR, CG, CB, 0.8f * in);
            for (int k = 1; k < 4; k++) {
                float v = k / 4f;
                float px = Mth.lerp(v, ix, qx), pz = Mth.lerp(v, iz, qz);
                Draw.line(add, m, px, dBottom, pz, px, dTop, pz, 1.5f, CR, CG, CB, 0.35f * in);
                Draw.line(add, m, ix, dBottom + dh * v, iz, qx, dBottom + dh * v, qz, 1.5f, CR, CG, CB, 0.3f * in);
            }
        }
        // light pouring through the gap
        if (open > 0.001f) {
            float my = dBottom + dh * 0.5f;
            Draw.line(add, m, gx, dBottom, gz, gx, dTop, gz, Math.max(2f, part * 2f), 1f, 1f, 1f, 0.6f * in * Math.min(1f, open * 4f));
            Draw.glow(add, m, gx, my, gz, 30f + 120f * open, BR, BG, BB, 0.45f * in * open);
        }
        // when it lands: a shockwave rolling out from its foot
        if (a >= SilentGate.DESCENT_END && a < SilentGate.SHOCK + 40) {
            float u = Fx.clamp01((a - SilentGate.DESCENT_END) / 40f);
            Draw.ring(add, m, gx, gy - hh, gz, 0f, 1f, 0f, 20f + 260f * Fx.easeOutCubic(u), 0f, CR, CG, CB, 0.7f * (1f - u));
            Draw.gwBurst(Draw.gw(), m, gx, gy - hh + 1f, gz, 60f + 140f * u, u, 6609L, CR, CG, CB, 0.9f);
        }
        float bloom = Fx.smooth((a - SilentGate.BLOOM_START) / 20f) * (1f - Fx.smooth((a - SilentGate.BLOOM_START - 20f) / 30f));
        if (bloom > 0f && e < 0f) {
            Draw.flare(add, m, gx, dBottom + dh * 0.5f, gz, 60f + 140f * bloom, 1f, 1f, 1f, bloom);
            Draw.glow(add, m, gx, dBottom + dh * 0.5f, gz, 250f * bloom, BR, BG, BB, 0.5f * bloom);
        }
    }
}
