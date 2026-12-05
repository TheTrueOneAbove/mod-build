package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trueoneabove.Packets;
import com.trueoneabove.Platform;
import com.trueoneabove.ability.Atomic;
import com.trueoneabove.client.Fx;
import com.trueoneabove.client.FxRenderTypes;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * I am Atomic on this client: the ground lighting up in circuits round the caster, walls of light rising, motes
 * drawn in, the word, the flash, then the column of light and the pressure rings rolling out from it.
 */
final class AtomicClient extends Part {
    private static final int SIDES = Platform.ANDROID ? 14 : 24;

    private static final class Cast {
        final int id;
        final float x, y, z;
        float started, released = -1f;
        boolean armed;

        Cast(int id, float x, float y, float z, float started) { this.id = id; this.x = x; this.y = y; this.z = z; this.started = started; }

        float age(float now) { return Atomic.castAge(now, started, released); }
    }

    private final Map<Integer, Cast> casts = new HashMap<>();

    private static int now() { return AbilityClient.tick; }

    private static float phase(float t, float a, float b) { return Atomic.phase(t, a, b); }

    @Override
    public void fx(Packets.AbilityFx m) {
        int t = now();
        Cast c = casts.get(m.entity);
        switch (m.kind) {
            case Atomic.FX_CHARGE -> {
                casts.put(m.entity, new Cast(m.entity, (float) m.x, (float) m.y, (float) m.z, t));
                AbilityClient.rumble(new Vec3(m.x, m.y, m.z), 0.3f, 70f, 40, 340);
            }
            case Atomic.FX_ARM -> {
                if (c == null) { c = new Cast(m.entity, (float) m.x, (float) m.y, (float) m.z, t); casts.put(m.entity, c); }
                c.started = t - Atomic.CHARGE;
                c.armed = true;
            }
            case Atomic.FX_RELEASE -> {
                if (c == null) { c = new Cast(m.entity, (float) m.x, (float) m.y, (float) m.z, t - Atomic.WAIT); casts.put(m.entity, c); }
                c.released = t + (m.f.length > 0 ? m.f[0] : 0f);
            }
            case Atomic.FX_BOOM -> {
                if (c == null) { c = new Cast(m.entity, (float) m.x, (float) m.y, (float) m.z, t - Atomic.WAIT); casts.put(m.entity, c); }
                // line the clock up with the server's: the blast is at 414
                c.released = t - (Atomic.DETONATION - Atomic.WAIT);
                AbilityClient.punch(new Vec3(m.x, m.y, m.z), 2.6f, 1f, 260f, 0, 1f, 1f, 1f);
                AbilityClient.rumble(new Vec3(m.x, m.y, m.z), 1.2f, 280f, 0, 380);
            }
            case Atomic.FX_CANCEL -> casts.remove(m.entity);
            default -> { }
        }
    }

    @Override
    public void tick(Minecraft mc) {
        int t = now();
        casts.values().removeIf(c -> c.age(t) >= Atomic.END + 2 || (c.released < 0f && t - c.started > 1500));
        if (mc.player == null) return;
        Cast mine = casts.get(mc.player.getId());
        if (mine != null && mine.age(t) < 826f) {
            // rooted: the server holds the caster where they stood, this keeps the view from fighting it
            mc.player.setDeltaMovement(Vec3.ZERO);
            if (mc.player.position().distanceToSqr(mine.x, mine.y, mine.z) > 0.0025D) mc.player.setPos(mine.x, mine.y, mine.z);
        }
    }

    @Override
    public boolean active() { return !casts.isEmpty(); }

    @Override
    public void clear() { casts.clear(); }

    // ------------------------------------------------------------------ light

    /** God Wand's heartbeat: two thumps every 28 ticks. */
    private static float heartbeat(float a) {
        if (a < 0f) return 0f;
        float m = a % 28f, d = Math.min(m, 28f - m), e = m - 5f;
        return (float) Math.max(Math.exp(-d * d / 2f), 0.6D * Math.exp(-e * e / 2f));
    }

    private static float fortressWave(float a) {
        if (a < 170f || a > 350f) return -1f;
        float m = (a - 170f) % 60f;
        if (m < 8f || m > 50f) return -1f;
        return 54f * phase(m, 8f, 50f);
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Draw.axes(cam);
        Vec3 cp = cam.getPosition();
        Matrix4f m = ps.last().pose();
        VertexConsumer add = buf.getBuffer(FxRenderTypes.GATE_ADD);
        float t = now() + pt;
        for (Cast c : casts.values()) {
            float a = c.age(t);
            float x = c.x - (float) cp.x, y = c.y - (float) cp.y, z = c.z - (float) cp.z;
            Entity who = mc.level.getEntity(c.id);
            float yaw = (who != null ? who.getViewYRot(pt) : 0f) * Mth.DEG_TO_RAD;
            if (a < Atomic.DETONATION) charging(add, m, c, a, x, y, z, yaw);
            else beam(add, m, a, x, y, z, yaw);
        }
    }

    private static void charging(VertexConsumer add, Matrix4f m, Cast c, float a, float x, float y, float z, float yaw) {
        float k = phase(a, 0f, Atomic.CHARGE);
        float chest = y + 1.1f;
        float gy = y + 0.06f;
        // the caster burns brighter as it gathers
        Draw.glow(add, m, x, chest, z, 1.5f + 3.5f * k, 0.66f, 0.34f, 1f, 0.25f + 0.45f * k);
        Draw.flare(add, m, x, chest, z, 0.6f + 1.4f * k, 0.9f, 0.7f, 1f, 0.3f + 0.5f * k);
        // the heartbeat, rolling out over the ground
        float beat = (a % 28f) / 28f;
        Draw.ring(add, m, x, gy, z, 0f, 1f, 0f, 1f + beat * Atomic.CAGE, beat * 2f, 0.62f, 0.3f, 1f, 0.5f * (1f - beat) * (0.3f + 0.7f * k));
        Draw.glow(add, m, x, chest, z, 2f + 2f * heartbeat(a), 0.74f, 0.4f, 1f, 0.25f * heartbeat(a));
        // circuits lighting across the ground out to the cage
        float circuit = phase(a, 20f, 200f);
        if (circuit > 0f) {
            int arms = 12;
            for (int i = 0; i < arms; i++) {
                float ang = i * Mth.TWO_PI / arms + 0.13f * Mth.sin(i * 3.1f);
                float r1 = Atomic.CAGE * circuit;
                // each arm jogs once along its way, like a trace on a board
                float jog = 0.35f + 0.3f * ((i * 7) % 5) / 5f;
                float mx = Mth.cos(ang) * r1 * jog, mz = Mth.sin(ang) * r1 * jog;
                float ang2 = ang + 0.18f * ((i & 1) == 0 ? 1f : -1f);
                Draw.line(add, m, x, gy, z, x + mx, gy, z + mz, 0.22f, 0.55f, 0.25f, 1f, 0.7f * circuit);
                Draw.line(add, m, x + mx, gy, z + mz, x + Mth.cos(ang2) * r1, gy, z + Mth.sin(ang2) * r1, 0.22f, 0.55f, 0.25f, 1f, 0.7f * circuit);
                Draw.flare(add, m, x + mx, gy + 0.1f, z + mz, 0.35f, 0.76f, 0.46f, 1f, 0.8f * circuit);
            }
            Draw.ring(add, m, x, gy, z, 0f, 1f, 0f, Atomic.CAGE * circuit, a * 0.004f, 0.58f, 0.28f, 1f, 0.55f * circuit);
        }
        // walls of light rising round the cage
        float wall = fortressWave(a);
        if (wall > 0f) {
            float fade = 1f - wall / 54f;
            for (int i = 0; i < 16; i++) {
                float ang = i * Mth.TWO_PI / 16f;
                float px = x + Mth.cos(ang) * Atomic.CAGE, pz = z + Mth.sin(ang) * Atomic.CAGE;
                Draw.line(add, m, px, gy, pz, px, gy + wall, pz, 4f, 0.58f, 0.28f, 1f, 0.35f * fade + 0.05f);
            }
            Draw.ring(add, m, x, gy + wall, z, 0f, 1f, 0f, Atomic.CAGE, 0f, 0.76f, 0.46f, 1f, 0.6f * fade);
        }
        // motes drawn up out of the ground into the caster
        int motes = Platform.ANDROID ? 14 : 28;
        for (int i = 0; i < motes; i++) {
            float s = ((a / 40f + i / (float) motes) % 1f);
            float ang = i * 2.39996f + Mth.floor(a / 40f + i / (float) motes) * 1.3f, r0 = Atomic.CAGE * (0.3f + 0.7f * Draw.hash(i * 31L));
            float r = r0 * (1f - s * s), h = Mth.sin(s * Mth.PI * 0.5f) * 1.1f;
            Draw.flare(add, m, x + Mth.cos(ang + s * 2f) * r, gy + h, z + Mth.sin(ang + s * 2f) * r, 0.3f, 0.82f, 0.55f, 1f, 0.8f * k * Mth.sin(s * Mth.PI));
        }
        // the shell of light folding round the caster
        float holo = 0.25f + 2.1f * phase(a, 290f, 370f);
        if (a > 290f) {
            for (int i = 0; i < 3; i++) {
                float tilt = i * 1.047f + a * 0.02f;
                Draw.ring(add, m, x, chest, z, Mth.cos(tilt), (i == 0 ? 1f : 0.2f), Mth.sin(tilt), holo, a * 0.05f * (i + 1), 0.76f, 0.46f, 1f, 0.6f);
            }
        }
        // the katana: forms at the caster's side, turns point-up and lifts overhead as the word comes
        if (a >= 296f) katana(add, m, a, x, y, z, yaw, 1f);
        // "Atomic": a sphere of light thrown out and pulled back in, the dark, then the flash
        if (a >= Atomic.WORD) {
            float rel = 1f + 34f * phase(a, 396f, 404f), comp = 1f - (float) Math.pow(Mth.clamp((a - 396f) / 10f, 0f, 1f), 3f);
            Draw.ring(add, m, x, chest, z, 0f, 1f, 0f, rel, 0f, 0.86f, 0.6f, 1f, 0.8f * comp);
            Draw.ring(add, m, x, chest, z, 1f, 0f, 0f, rel, 0f, 0.86f, 0.6f, 1f, 0.5f * comp);
            Draw.ring(add, m, x, chest, z, 0f, 0f, 1f, rel, 0f, 0.86f, 0.6f, 1f, 0.5f * comp);
            Draw.glow(add, m, x, chest, z, rel * 1.4f, 0.66f, 0.34f, 1f, 0.3f * comp);
            float flash = phase(a, 406f, 408f) * (1f - phase(a, 408f, 410f));
            if (c.released < 0f && a >= Atomic.WAIT) {
                // waiting on Alt: a held breath of light
                float pulse = 0.6f + 0.4f * Mth.sin(a * 0.5f);
                Draw.flare(add, m, x, chest, z, 2.5f * pulse, 1f, 1f, 1f, 0.85f);
                Draw.glow(add, m, x, chest, z, 7f * pulse, 0.66f, 0.34f, 1f, 0.45f);
            }
            if (flash > 0f) Draw.flare(add, m, x, chest, z, 6f + 30f * flash, 1f, 1f, 1f, flash);
        }
    }

    // ------------------------------------------------------------------ the katana

    /** A katana drawn in light: hilt, guard, a gently bowed blade with a white edge, energy running up it, a bright tip. */
    private static void blade(VertexConsumer add, Matrix4f m, float bx, float by, float bz, float dx, float dy, float dz,
                              float bendX, float bendZ, float len, float time, float alpha) {
        if (alpha <= 0.01f || len <= 0.05f) return;
        float hl = 0.6f;
        float hx = bx + dx * hl, hy = by + dy * hl, hz = bz + dz * hl;
        // tsuka (wrapped hilt) and tsuba (guard)
        Draw.line(add, m, bx, by, bz, hx, hy, hz, 0.12f, 0.42f, 0.14f, 0.8f, 0.9f * alpha);
        for (int i = 0; i < 4; i++) {
            float u = (i + 0.5f) / 4f;
            Draw.flare(add, m, bx + dx * hl * u, by + dy * hl * u, bz + dz * hl * u, 0.1f, 0.9f, 0.7f, 1f, 0.7f * alpha);
        }
        Draw.ring(add, m, hx, hy, hz, dx, dy, dz, 0.2f, 0f, 0.9f, 0.7f, 1f, 0.9f * alpha);
        // the blade, six bowed segments
        final int segs = 6;
        float px = hx, py = hy, pz = hz;
        for (int i = 1; i <= segs; i++) {
            float u = i / (float) segs, bow = 0.07f * len * 4f * u * (1f - u);
            float qx = hx + dx * len * u + bendX * bow, qy = hy + dy * len * u, qz = hz + dz * len * u + bendZ * bow;
            Draw.line(add, m, px, py, pz, qx, qy, qz, 0.3f, 0.62f, 0.3f, 1f, 0.45f * alpha);
            Draw.line(add, m, px, py, pz, qx, qy, qz, 0.075f, 1f, 0.95f, 1f, 0.95f * alpha);
            px = qx; py = qy; pz = qz;
        }
        // energy running up the edge
        for (int i = 0; i < 5; i++) {
            float u = (time * 0.035f + i / 5f) % 1f;
            float bow = 0.07f * len * 4f * u * (1f - u);
            Draw.flare(add, m, hx + dx * len * u + bendX * bow, hy + dy * len * u, hz + dz * len * u + bendZ * bow,
                    0.3f, 0.86f, 0.6f, 1f, 0.9f * alpha * Mth.sin(u * Mth.PI));
        }
        // kissaki: the point of the blade
        Draw.glow(add, m, px, py, pz, 1.3f, 0.7f, 0.35f, 1f, 0.55f * alpha);
        Draw.flare(add, m, px, py, pz, 0.55f, 1f, 1f, 1f, 0.9f * alpha);
    }

    /** The katana at its place by the caster: forms at 296, turns point-up by 396, lifts overhead on the word. */
    private static void katana(VertexConsumer add, Matrix4f m, float a, float x, float y, float z, float yaw, float vis) {
        float appear = phase(a, 296f, 326f) * vis;
        if (appear <= 0.01f) return;
        float fx = -Mth.sin(yaw), fz = Mth.cos(yaw), rx = -Mth.cos(yaw), rz = -Mth.sin(yaw);
        float turn = 1f - phase(a, 300f, 396f), lift = phase(a, 396f, 406f);
        float theta = 2.3f * turn + 0.05f * Mth.sin(a * 0.15f);
        // the point swings from low and forward up to the sky
        float dx = fx * Mth.sin(theta) * 0.85f + rx * Mth.sin(theta) * 0.15f, dy = Mth.cos(theta), dz = fz * Mth.sin(theta) * 0.85f + rz * Mth.sin(theta) * 0.15f;
        float dl = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        dx /= dl; dy /= dl; dz /= dl;
        float bx = x + rx * 0.7f + fx * (0.55f - 0.3f * lift), by = y + 0.95f + 1.0f * lift, bz = z + rz * 0.7f + fz * (0.55f - 0.3f * lift);
        // the draw: a ring of light at the hand and a flash
        float flash = phase(a, 296f, 304f) * (1f - phase(a, 304f, 326f));
        Draw.glow(add, m, bx, by, bz, 1.2f + 2.5f * flash, 0.7f, 0.35f, 1f, 0.5f * flash);
        float len = 3.3f * (0.3f + 0.7f * phase(a, 296f, 316f)) * (1f + 0.12f * lift);
        blade(add, m, bx, by, bz, dx, dy, dz, fx, fz, len, a, appear);
        if (a >= Atomic.WORD) {
            // raised, it throws a thin column of light to the sky
            float up = phase(a, 400f, 410f) * vis;
            float tx = bx + dx * (len + 0.6f), ty = by + dy * (len + 0.6f), tz = bz + dz * (len + 0.6f);
            Draw.line(add, m, tx, ty, tz, tx, ty + 180f, tz, 0.5f, 0.66f, 0.34f, 1f, 0.5f * up);
            Draw.line(add, m, tx, ty, tz, tx, ty + 180f, tz, 0.12f, 1f, 0.95f, 1f, 0.8f * up);
        }
    }

    /** Eight cuts, a few ticks apart, each an arc of white-violet light round the caster that sweeps and fades. */
    private static void slashes(VertexConsumer add, Matrix4f m, float b, float x, float y, float z) {
        final float[] start = {0f, 1.7f, 3.3f, 5.1f, 6.6f, 8.6f, 10.4f, 12.8f};
        final int segs = Platform.ANDROID ? 8 : 14;
        for (int i = 0; i < start.length; i++) {
            float lt = b - start[i];
            if (lt < 0f || lt > 7f) continue;
            long sd = 9100L + i * 17L;
            float th = Draw.hash(sd) * Mth.TWO_PI, vy = Draw.hash(sd + 1L) * 1.6f - 0.8f, hr = Mth.sqrt(1f - vy * vy);
            float nx = Mth.cos(th) * hr, ny = vy, nz = Mth.sin(th) * hr;
            float hx = Math.abs(ny) < 0.9f ? 0f : 1f, hy = Math.abs(ny) < 0.9f ? 1f : 0f;
            float e1x = hy * nz, e1y = -hx * nz, e1z = hx * ny - hy * nx;
            float el = Mth.sqrt(e1x * e1x + e1y * e1y + e1z * e1z);
            e1x /= el; e1y /= el; e1z /= el;
            float e2x = ny * e1z - nz * e1y, e2y = nz * e1x - nx * e1z, e2z = nx * e1y - ny * e1x;
            float rad = 5f + 5f * Draw.hash(sd + 2L), ang0 = Draw.hash(sd + 3L) * Mth.TWO_PI, sweep = (i % 2 == 0 ? 2.4f : -2.4f);
            float head = Mth.clamp(lt / 2.5f, 0f, 1f), tail = Mth.clamp((lt - 1.5f) / 4f, 0f, 1f);
            head = 1f - (1f - head) * (1f - head);
            float fade = 1f - Mth.clamp((lt - 2f) / 5f, 0f, 1f);
            float ox = 0f, oy = 0f, oz = 0f;
            for (int k = 0; k <= segs; k++) {
                float u = tail + (head - tail) * k / (float) segs;
                float ph = ang0 + sweep * u;
                float cx = x + (e1x * Mth.cos(ph) + e2x * Mth.sin(ph)) * rad, cy = y + (e1y * Mth.cos(ph) + e2y * Mth.sin(ph)) * rad,
                        cz = z + (e1z * Mth.cos(ph) + e2z * Mth.sin(ph)) * rad;
                if (k > 0) {
                    float w = 0.15f + 1.1f * (k / (float) segs);
                    Draw.line(add, m, ox, oy, oz, cx, cy, cz, w, 0.7f, 0.35f, 1f, 0.7f * fade);
                    Draw.line(add, m, ox, oy, oz, cx, cy, cz, w * 0.3f, 1f, 0.95f, 1f, fade);
                }
                ox = cx; oy = cy; oz = cz;
            }
            Draw.flare(add, m, ox, oy, oz, 1.6f, 1f, 0.95f, 1f, fade);
        }
    }

    private static void beam(VertexConsumer add, Matrix4f m, float a, float x, float y, float z, float yaw) {
        float vis = 1f - phase(a, 814f, 834f);
        float r = Atomic.beamRadius(a), h = Atomic.beamHeight(a);
        float b = a - Atomic.DETONATION;
        // the flurry: the blade cuts the air round the caster eight times before the column rises
        if (b < 34f) {
            katana(add, m, a, x, y, z, yaw, 1f - phase(b, 12f, 32f));
            slashes(add, m, b, x, y + 1.1f, z);
        }
        // the flash
        float fl = 1f - Fx.clamp01(b / 26f);
        if (fl > 0f) {
            Draw.flare(add, m, x, y + 2f, z, 20f + 90f * (1f - fl), 1f, 1f, 1f, fl);
            Draw.glow(add, m, x, y + 2f, z, 40f + 160f * (1f - fl), 0.78f, 0.45f, 1f, 0.8f * fl);
        }
        Draw.streaks(add, m, x, y + 2f, z, 48, 160f, Fx.clamp01(b / 40f), 3f, true, 7311L, 0.88f, 0.66f, 1f, 0.9f);
        Draw.streaks(add, m, x, y + 2f, z, 24, 90f, Fx.clamp01(b / 26f), 2f, true, 1913L, 1f, 1f, 1f, 0.9f);
        Draw.gwBurst(Draw.gw(), m, x, y + 1f, z, 110f, Fx.clamp01(b / 70f), 5101L, 0.82f, 0.55f, 1f, 1f);
        if (r > 0.2f && h > 0.5f) {
            float bottom = y - Atomic.BEAM_DEPTH, top = y + h;
            // the column: a wall of light, an inner shell and a white-hot heart
            float w = Math.max(2f, Mth.TWO_PI * r / SIDES * 1.25f);
            for (int i = 0; i < SIDES; i++) {
                float ang = i * Mth.TWO_PI / SIDES + a * 0.004f;
                float px = x + Mth.cos(ang) * r, pz = z + Mth.sin(ang) * r;
                Draw.line(add, m, px, bottom, pz, px, top, pz, w, 0.58f, 0.28f, 1f, 0.2f * vis);
            }
            for (int i = 0; i < SIDES / 2; i++) {
                float ang = i * Mth.TWO_PI / (SIDES / 2f) - a * 0.006f;
                float px = x + Mth.cos(ang) * r * 0.55f, pz = z + Mth.sin(ang) * r * 0.55f;
                Draw.line(add, m, px, bottom, pz, px, top, pz, w * 0.8f, 0.78f, 0.45f, 1f, 0.16f * vis);
            }
            Draw.line(add, m, x, bottom, z, x, top, z, Math.max(4f, r * 0.25f), 1f, 1f, 1f, 0.5f * vis);
            // rings stacked up its height, densest near the ground
            for (int j = 0; j < 12; j++) {
                float k = j / 11f, ry = y + h * k * k;
                Draw.ring(add, m, x, ry, z, 0f, 1f, 0f, r * (1.02f + 0.03f * Mth.sin(a * 0.2f + j)), a * 0.01f * (j % 2 == 0 ? 1f : -1f),
                        0.66f, 0.34f, 1f, 0.4f * vis * (1f - 0.6f * k));
            }
            // where it meets the ground: a rim of white fire
            Draw.ring(add, m, x, y + 0.3f, z, 0f, 1f, 0f, r * 1.05f, -a * 0.01f, 1f, 1f, 1f, 0.85f * vis);
            Draw.glow(add, m, x, y + 1f, z, r * 2.2f, 0.62f, 0.3f, 1f, 0.35f * vis);
        }
        // pressure rolling out across the land
        float pr = Atomic.pressure(a);
        if (pr > 0f) {
            for (int i = 0; i < 4; i++) {
                float rw = Atomic.pressureWave(a, i);
                float lap = (rw - r) / 32f;
                Draw.ring(add, m, x, y + 0.6f, z, 0f, 1f, 0f, rw, 0f, 0.9f, 0.7f, 1f, 0.6f * pr * (1f - lap));
            }
        }
    }
}
