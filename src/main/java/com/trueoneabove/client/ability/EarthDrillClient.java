package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trueoneabove.Packets;
import com.trueoneabove.ability.EarthDrill;
import com.trueoneabove.client.Fx;
import com.trueoneabove.client.FxRenderTypes;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Earth Drill on this client: the ground tearing loose and climbing into the sky, packing into a boulder, twisting
 * into a red-hot spiral drill and driving down into the ground.
 */
final class EarthDrillClient extends Part {
    private static final BlockState[] ROCK = {
            Blocks.STONE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState(),
            Blocks.ANDESITE.defaultBlockState(), Blocks.TUFF.defaultBlockState(), Blocks.COBBLED_DEEPSLATE.defaultBlockState(),
            Blocks.DIRT.defaultBlockState(), Blocks.BASALT.defaultBlockState()};
    private static final int DRAW_CAP = 900;
    private static final float GOLDEN = 2.39996323f, DEG = 57.29578f;

    private static final class Charge {
        final int start;
        int stage = 1, levelAt = -100;

        Charge(int start) { this.start = start; }
    }

    private static final class Drill {
        final int start, stage, n, real;
        final float tx, ty, tz, cx, cy, cz, br, drop, size;
        final BlockState[] state;
        /** Where each block starts (on the ground), and its four random numbers. */
        final float[] sx, sy, sz, h;
        /** Its place in the boulder (unit direction) and in the drill (0 base .. 1 tip). */
        final float[] fx, fy, fz, v;
        /** Laid out for this frame: position and turn. */
        final float[] px, py, pz, yaw, pitch, scale;
        float laidAt = Float.NaN;

        Drill(int start, int stage, float tx, float ty, float tz, float cx, float cy, float cz, int n, int real) {
            this.start = start; this.stage = stage; this.n = n; this.real = real;
            this.tx = tx; this.ty = ty; this.tz = tz; this.cx = cx; this.cy = cy; this.cz = cz;
            this.br = (float) EarthDrill.BOULDER[stage - 1];
            // the tip starts 3.2 boulder-radii under the boulder's middle and ends at the target
            this.drop = (ty + 0.3f) - (cy - 3.2f * br);
            this.size = Mth.clamp(Mth.sqrt(4f * Mth.PI * br * br / Math.max(1, n)) * 1.2f, 0.6f, 1.5f);
            state = new BlockState[n];
            sx = new float[n]; sy = new float[n]; sz = new float[n]; h = new float[n * 4];
            fx = new float[n]; fy = new float[n]; fz = new float[n]; v = new float[n];
            px = new float[n]; py = new float[n]; pz = new float[n]; yaw = new float[n]; pitch = new float[n]; scale = new float[n];
        }
    }

    private static final class Bit {
        final BlockState state;
        double x, y, z, px, py, pz, vx, vy, vz;
        final float spin, size;
        final int start, life;

        Bit(BlockState state, double x, double y, double z, double vx, double vy, double vz, float spin, float size, int start, int life) {
            this.state = state; this.x = this.px = x; this.y = this.py = y; this.z = this.pz = z;
            this.vx = vx; this.vy = vy; this.vz = vz; this.spin = spin; this.size = size; this.start = start; this.life = life;
        }
    }

    private static final class Impact {
        final float x, y, z, r;
        final int stage, start;
        /** The ground tearing loose at the launch (otherwise the drill striking home). */
        final boolean launch;

        Impact(float x, float y, float z, float r, int stage, int start, boolean launch) {
            this.x = x; this.y = y; this.z = z; this.r = r; this.stage = stage; this.start = start; this.launch = launch;
        }
    }

    private final Map<Integer, Charge> charges = new HashMap<>();
    private final List<Drill> drills = new ArrayList<>();
    private final List<Bit> bits = new ArrayList<>();
    private final List<Impact> impacts = new ArrayList<>();

    private static int now() { return AbilityClient.tick; }

    @Override
    public void fx(Packets.AbilityFx m) {
        int t = now();
        switch (m.kind) {
            case EarthDrill.FX_CHARGE -> charges.put(m.entity, new Charge(t));
            case EarthDrill.FX_LEVEL -> {
                Charge c = charges.get(m.entity);
                if (c != null && m.f.length > 0) { c.stage = (int) m.f[0]; c.levelAt = t; }
            }
            case EarthDrill.FX_CANCEL -> charges.remove(m.entity);
            case EarthDrill.FX_LAUNCH -> {
                charges.remove(m.entity);
                AbilityClient.accent(new Vec3(m.x, m.y, m.z), 5f, 1f, 0.7f, 0.4f, 0, com.trueoneabove.Sfx.HIT_HEAVY_S.get(), 1.4f, 0.8f);
                if (m.f.length >= 4 && m.n.length >= 1) launch(m, t);
            }
            case EarthDrill.FX_IMPACT -> {
                AbilityClient.punch(new Vec3(m.x, m.y, m.z), 1.7f, 0.7f, 160f, 0, 1f, 0.75f, 0.5f);
                AbilityClient.rumble(new Vec3(m.x, m.y, m.z), 0.8f, 180f, 0, 50);
                if (m.f.length >= 3) impact(m, t);
            }
            default -> { }
        }
    }

    private void launch(Packets.AbilityFx m, int t) {
        int stage = Mth.clamp((int) m.f[3], 1, 4);
        int real = Math.min(m.l.length, m.n.length - 1);
        int n = Mth.clamp(Math.max(real, m.n[0]), 0, 600);
        if (n <= 0) return;
        float tx = (float) m.x + 0.5f, ty = (float) m.y + 0.5f, tz = (float) m.z + 0.5f;
        Drill d = new Drill(t, stage, tx, ty, tz, m.f[0], m.f[1], m.f[2], n, real);
        float gather = (float) EarthDrill.RADIUS[stage - 1];
        long seed = (long) m.x * 341873128712L + (long) m.z * 132897987541L + (long) m.y;
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < 4; k++) d.h[i * 4 + k] = Draw.hash(seed + i * 4L + k);
            if (i < real) {
                BlockPos bp = BlockPos.of(m.l[i]);
                d.state[i] = Block.stateById(m.n[i + 1]);
                d.sx[i] = bp.getX() + 0.5f; d.sy[i] = bp.getY() + 0.5f; d.sz[i] = bp.getZ() + 0.5f;
            } else {
                // the rest of the boulder comes up out of the ground under the gathered surface
                float a = d.h[i * 4] * Mth.TWO_PI, r = gather * Mth.sqrt(d.h[i * 4 + 1]);
                d.state[i] = ROCK[(int) (d.h[i * 4 + 2] * ROCK.length) % ROCK.length];
                d.sx[i] = tx + Mth.cos(a) * r; d.sy[i] = ty - 1.5f - d.h[i * 4 + 3] * 2f; d.sz[i] = tz + Mth.sin(a) * r;
            }
            // a fibonacci point on the sphere for the boulder; a golden-ratio step for the drill
            float k = (i + 0.5f) / n, yy = 1f - 2f * k, rr = Mth.sqrt(Math.max(0f, 1f - yy * yy)), th = GOLDEN * i;
            d.fx[i] = Mth.cos(th) * rr; d.fy[i] = yy; d.fz[i] = Mth.sin(th) * rr;
            d.v[i] = (i * 0.618034f + 0.5f * d.h[i * 4 + 3]) % 1f;
        }
        drills.add(d);
        impacts.add(new Impact(tx, ty + 0.6f, tz, gather, stage, t, true));
    }

    private void impact(Packets.AbilityFx m, int t) {
        float x = (float) m.x, y = (float) m.y, z = (float) m.z;
        int stage = Mth.clamp((int) m.f[2], 1, 4);
        impacts.add(new Impact(x, y + 0.5f, z, m.f[0], stage, t, false));
        Drill d = null;
        for (Drill e : drills) {
            if (Math.abs(e.tx - x) < 2f && Math.abs(e.tz - z) < 2f && (d == null || e.start < d.start)) d = e;
        }
        if (d == null) return;
        drills.remove(d);
        // the drill shatters: its blocks thrown out of the pit
        RandomSource rnd = RandomSource.create(t * 31L + d.start);
        int step = Math.max(1, d.n / 160);
        layout(d, EarthDrill.IMPACT);
        for (int i = 0; i < d.n && bits.size() < 500; i += step) {
            double ox = d.px[i] - d.tx, oz = d.pz[i] - d.tz;
            double len = Math.sqrt(ox * ox + oz * oz);
            double a = len < 0.01D ? rnd.nextDouble() * Math.PI * 2.0D : Math.atan2(oz, ox) + rnd.nextGaussian() * 0.3D;
            double sp = (0.35D + rnd.nextDouble() * 0.55D) * (0.7D + stage * 0.3D);
            bits.add(new Bit(d.state[i], d.tx + Math.cos(a) * 0.8D, d.ty + 0.8D, d.tz + Math.sin(a) * 0.8D,
                    Math.cos(a) * sp, 0.55D + rnd.nextDouble() * (0.5D + stage * 0.2D), Math.sin(a) * sp,
                    (float) rnd.nextGaussian() * 25f, d.size * (0.45f + rnd.nextFloat() * 0.4f), t, 35 + rnd.nextInt(30)));
        }
    }

    @Override
    public void tick(Minecraft mc) {
        int t = now();
        charges.values().removeIf(c -> t - c.start > 1300);
        drills.removeIf(d -> t - d.start > EarthDrill.IMPACT + 4);
        impacts.removeIf(i -> t - i.start > 60);
        Iterator<Bit> it = bits.iterator();
        while (it.hasNext()) {
            Bit b = it.next();
            if (t - b.start > b.life) { it.remove(); continue; }
            b.px = b.x; b.py = b.y; b.pz = b.z;
            b.vy -= 0.05D;
            b.vx *= 0.97D; b.vy *= 0.98D; b.vz *= 0.97D;
            b.x += b.vx; b.y += b.vy; b.z += b.vz;
        }
    }

    @Override
    public boolean active() { return !charges.isEmpty() || !drills.isEmpty() || !bits.isEmpty() || !impacts.isEmpty(); }

    @Override
    public void clear() {
        charges.clear();
        drills.clear();
        bits.clear();
        impacts.clear();
    }

    // ------------------------------------------------------------------ the timeline

    /** How far the drill has turned (radians) at age a: it winds up from 88 to 158 and keeps that speed. */
    private static float spin(float a) {
        float s = a - EarthDrill.ASSEMBLY_END;
        if (s <= 0f) return 0f;
        if (s < 70f) return 0.04f * s + 0.0039f * s * s;
        return 21.91f + 0.586f * (s - 70f);
    }

    /** Where every block is at age a: rising, orbiting, packed into the boulder, twisted into the drill, falling. */
    private static void layout(Drill d, float a) {
        if (a == d.laidAt) return;
        d.laidAt = a;
        float br = d.br, sp = spin(a), boulderTurn = a * 0.035f;
        float cb = Mth.cos(boulderTurn), sb = Mth.sin(boulderTurn);
        float fall = a > EarthDrill.SPIN_END ? Fx.clamp01((a - EarthDrill.SPIN_END) / (EarthDrill.IMPACT - EarthDrill.SPIN_END)) : 0f;
        float drop = d.drop * fall * fall;
        float baseR = br * 1.2f, top = d.cy + 0.8f * br, length = 4f * br;
        for (int i = 0; i < d.n; i++) {
            float h1 = d.h[i * 4], h2 = d.h[i * 4 + 1], h3 = d.h[i * 4 + 2], h4 = d.h[i * 4 + 3];
            // up off the ground into a wide orbit round the gathering point
            float th = h1 * Mth.TWO_PI + a * (0.05f + 0.05f * h2), ro = br * (1.9f + 1.5f * h3);
            float ox = d.cx + Mth.cos(th) * ro, oy = d.cy + (h4 - 0.5f) * br * 1.8f + Mth.sin(a * 0.07f + h1 * 6f) * 0.6f, oz = d.cz + Mth.sin(th) * ro;
            float u = Fx.smoother((a - h4 * 14f) / 30f);
            float x = Mth.lerp(u, d.sx[i], ox), y = Mth.lerp(u, d.sy[i], oy) + Mth.sin(u * Mth.PI) * (3f + 5f * h1), z = Mth.lerp(u, d.sz[i], oz);
            float tumbleYaw = h1 * 360f + a * (h2 - 0.5f) * 16f, tumblePitch = h3 * 360f + a * (h4 - 0.5f) * 12f;
            float yawDeg = tumbleYaw, pitchDeg = tumblePitch;
            float s = Mth.lerp(u, i < d.real ? 1f : 0.2f, d.size);
            // packed into the boulder
            float w = a > 46f ? Fx.smoother((a - 46f - h1 * 12f) / 26f) : 0f;
            if (w > 0f) {
                float rad = br * (0.72f + 0.28f * h2);
                float bx = d.fx[i] * rad, bz = d.fz[i] * rad;
                x = Mth.lerp(w, x, d.cx + bx * cb - bz * sb);
                y = Mth.lerp(w, y, d.cy + d.fy[i] * rad);
                z = Mth.lerp(w, z, d.cz + bx * sb + bz * cb);
                yawDeg = Mth.lerp(w, tumbleYaw, h1 * 90f - boulderTurn * DEG);
                pitchDeg = Mth.lerp(w, tumblePitch, h3 * 30f);
            }
            // twisted into the drill: three flutes spiralling down to a point
            float mm = a > EarthDrill.ASSEMBLY_END ? Fx.smoother((a - EarthDrill.ASSEMBLY_END - h2 * 10f) / 18f) : 0f;
            if (mm > 0f) {
                float vv = d.v[i];
                float r = baseR * (float) Math.pow(1f - vv, 0.85f) * (h3 < 0.25f ? 0.35f : 0.78f + 0.22f * h4);
                float ang = (i % 3) * (Mth.TWO_PI / 3f) + vv * 5.5f + sp;
                x = Mth.lerp(mm, x, d.cx + Mth.cos(ang) * r);
                y = Mth.lerp(mm, y, top - vv * length);
                z = Mth.lerp(mm, z, d.cz + Mth.sin(ang) * r);
                yawDeg = Mth.lerp(mm, yawDeg, -ang * DEG);
                pitchDeg = Mth.lerp(mm, pitchDeg, 0f);
                s = Mth.lerp(mm, s, d.size * (1f - 0.45f * vv));
            }
            d.px[i] = x; d.py[i] = y + drop; d.pz[i] = z;
            d.yaw[i] = yawDeg; d.pitch[i] = pitchDeg; d.scale[i] = s;
        }
    }

    // ------------------------------------------------------------------ light

    @Override
    public void render(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Draw.axes(cam);
        Vec3 c = cam.getPosition();
        Matrix4f m = ps.last().pose();
        VertexConsumer add = buf.getBuffer(FxRenderTypes.GATE_ADD);
        float t = now() + pt;
        for (Map.Entry<Integer, Charge> e : charges.entrySet()) {
            Entity who = mc.level.getEntity(e.getKey());
            if (who == null) continue;
            Charge ch = e.getValue();
            float age = t - ch.start;
            Vec3 feet = who.getPosition(pt);
            float x = (float) (feet.x - c.x), y = (float) (feet.y - c.y) + 0.05f, z = (float) (feet.z - c.z);
            float grow = Fx.clamp01(age / 68f);
            // a red ring turning at the caster's feet, and embers drawn in
            Draw.ring(add, m, x, y, z, 0f, 1f, 0f, 1.2f + 1.6f * grow, age * 0.08f, 1f, 0.15f, 0.12f, 0.45f + 0.1f * ch.stage);
            Draw.glow(add, m, x, y + 1f, z, 1.5f + grow * 1.5f, 1f, 0.1f, 0.1f, 0.12f + 0.04f * ch.stage);
            for (int i = 0; i < 4 + ch.stage * 2; i++) {
                float k = ((age * 0.05f + i * 0.173f) % 1f), a = i * 2.39f + age * 0.06f, r = 3.5f * (1f - k);
                Draw.flare(add, m, x + Mth.cos(a) * r, y + 0.2f + k * 1.4f, z + Mth.sin(a) * r, 0.18f, 1f, 0.35f, 0.15f, 0.8f * k);
            }
            float lv = Fx.clamp01((t - ch.levelAt) / 12f);
            if (lv < 1f) {
                Draw.ring(add, m, x, y, z, 0f, 1f, 0f, 1f + 5f * Fx.easeOutCubic(lv), lv * 3f, 1f, 0.3f, 0.2f, 0.85f * (1f - lv));
            }
            // where it will land (only the caster sees the marker)
            if (mc.player != null && who == mc.player) {
                HitResult hr = mc.player.pick(EarthDrill.RANGE[ch.stage - 1], pt, true);
                if (hr instanceof BlockHitResult bh && hr.getType() == HitResult.Type.BLOCK) {
                    Vec3 hp = Vec3.atCenterOf(bh.getBlockPos());
                    float r = (float) EarthDrill.RADIUS[ch.stage - 1];
                    float mx = (float) (hp.x - c.x), my = (float) (hp.y + 0.56D - c.y), mz = (float) (hp.z - c.z);
                    Draw.ring(add, m, mx, my, mz, 0f, 1f, 0f, r, -age * 0.03f, 1f, 0.12f, 0.1f, 0.35f);
                    Draw.ring(add, m, mx, my, mz, 0f, 1f, 0f, r * 0.45f, age * 0.05f, 1f, 0.3f, 0.15f, 0.3f);
                }
            }
        }
        for (Drill d : drills) {
            float a = t - d.start;
            if (a >= EarthDrill.IMPACT) continue;
            float cx = d.cx - (float) c.x, cy = d.cy - (float) c.y, cz = d.cz - (float) c.z;
            // the gathering point: a dull red heart that the ground circles
            float form = Fx.smooth(a / 40f);
            if (a < EarthDrill.ASSEMBLY_END) {
                Draw.glow(add, m, cx, cy, cz, d.br * (1.5f + form), 1f, 0.15f, 0.1f, 0.35f * form);
                Draw.ring(add, m, cx, cy, cz, 0f, 1f, 0f, d.br * (2.5f + 1.2f * Mth.sin(a * 0.1f)), a * 0.05f, 1f, 0.25f, 0.15f, 0.3f * form);
            }
            // a dust column climbing from the ground while it rises
            float rise = Fx.clamp01(1f - a / 60f);
            if (rise > 0f) {
                float gx = d.tx - (float) c.x, gy = d.ty - (float) c.y, gz = d.tz - (float) c.z;
                Draw.line(add, m, gx, gy, gz, cx, cy, cz, d.br * 2.2f, 0.75f, 0.4f, 0.3f, 0.18f * rise * Fx.smooth(a / 8f));
                Draw.ring(add, m, gx, gy + 0.6f, gz, 0f, 1f, 0f, (float) EarthDrill.RADIUS[d.stage - 1] * (1f + 0.3f * (1f - rise)), a * 0.04f,
                        0.9f, 0.45f, 0.3f, 0.4f * rise);
            }
            // the drill heats until it glows
            float heat = Fx.smooth((a - 96f) / 50f);
            if (heat > 0f) {
                layout(d, a);
                int step = Math.max(1, d.n / 140);
                for (int i = 0; i < d.n; i += step) {
                    Draw.glow(add, m, d.px[i] - (float) c.x, d.py[i] - (float) c.y, d.pz[i] - (float) c.z, d.scale[i] * 1.8f,
                            1f, 0.22f, 0.06f, 0.3f * heat);
                }
                float fall = a > EarthDrill.SPIN_END ? Fx.clamp01((a - EarthDrill.SPIN_END) / (EarthDrill.IMPACT - EarthDrill.SPIN_END)) : 0f;
                float drop = d.drop * fall * fall;
                float tipY = d.cy - 3.2f * d.br + drop - (float) c.y;
                Draw.flare(add, m, cx, tipY, cz, d.br * 0.9f, 1f, 0.45f, 0.2f, 0.8f * heat);
                Draw.glow(add, m, cx, tipY + d.br * 1.5f, cz, d.br * 3.5f, 1f, 0.1f, 0.05f, 0.35f * heat);
                // spiral heat rings sliding down its length as it spins
                for (int k = 0; k < 4; k++) {
                    float v = ((a * 0.06f + k * 0.25f) % 1f);
                    float ry = d.cy + 0.8f * d.br - v * 4f * d.br + drop - (float) c.y;
                    float rr = d.br * 1.2f * (float) Math.pow(1f - v, 0.85f) + 0.4f;
                    Draw.ring(add, m, cx, ry, cz, 0f, 1f, 0f, rr * 1.3f, spin(a), 1f, 0.3f, 0.1f, 0.5f * heat * (1f - v));
                }
                if (fall > 0f) {
                    // the trail it leaves coming down
                    Draw.line(add, m, cx, tipY, cz, cx, tipY + 4f * d.br + 10f * fall, cz, d.br * 1.8f, 1f, 0.25f, 0.1f, 0.4f * fall);
                }
            }
        }
        for (Impact i : impacts) {
            float age = t - i.start;
            float x = i.x - (float) c.x, y = i.y - (float) c.y, z = i.z - (float) c.z;
            boolean launch = i.launch;
            float u = Fx.clamp01(age / (launch ? 22f : 30f)), f = 1f - u;
            if (launch) {
                // the ground tearing up: a brown-red shock ring and a flash
                Draw.ring(add, m, x, y, z, 0f, 1f, 0f, i.r * (0.5f + 0.9f * Fx.easeOutCubic(u)), u, 0.95f, 0.5f, 0.3f, 0.7f * f);
                Draw.flare(add, m, x, y + 1f, z, (2f + i.stage) * f * f, 1f, 0.6f, 0.4f, 0.8f * f);
                Draw.gwBurst(Draw.gw(), m, x, y + 0.5f, z, i.r * 0.9f, u, 6401L + (long) i.x, 1f, 0.55f, 0.35f, 0.9f);
                continue;
            }
            float reach = i.r * 1.6f;
            Draw.flare(add, m, x, y + 1f, z, (4f + i.stage * 2f) * f * f + 0.3f, 1f, 0.8f, 0.6f, f * f);
            Draw.streaks(add, m, x, y + 1f, z, 22 + 6 * i.stage, reach * 1.1f, Fx.clamp01(age / 28f), 1.4f + 0.3f * i.stage, true, 211L + (long) i.x, 1f, 0.55f, 0.2f, 0.9f);
            Draw.streaks(add, m, x, y + 1f, z, 10, reach * 0.7f, Fx.clamp01(age / 20f), 0.8f, true, 77L + (long) i.z, 1f, 0.9f, 0.7f, 0.9f);
            Draw.glow(add, m, x, y + 1f, z, reach * 1.2f, 1f, 0.25f, 0.1f, 0.55f * f);
            Draw.gwBurst(Draw.gw(), m, x, y + 1f, z, reach * 1.3f, Fx.clamp01(age / 40f), 6409L + (long) i.z, 1f, 0.5f, 0.25f, 1f);
            Draw.ring(add, m, x, y, z, 0f, 1f, 0f, 1f + reach * Fx.easeOutCubic(u), u * 2f, 1f, 0.35f, 0.15f, 0.9f * f);
            float u2 = Fx.clamp01(age / 45f);
            Draw.ring(add, m, x, y + 0.3f, z, 0f, 1f, 0f, 1f + reach * 1.7f * Fx.easeOutCubic(u2), -u2, 1f, 0.6f, 0.4f, 0.5f * (1f - u2));
            // a column of heat and dust over the pit
            float col = Fx.clamp01(age / 6f) * (1f - Fx.clamp01((age - 10f) / 40f));
            Draw.line(add, m, x, y, z, x, y + 14f + i.stage * 6f, z, i.r * 0.8f, 1f, 0.3f, 0.12f, 0.45f * col);
        }
    }

    // ------------------------------------------------------------------ rock

    @Override
    public boolean renderBlocks(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        Vec3 c = cam.getPosition();
        BlockRenderDispatcher br = mc.getBlockRenderer();
        float t = now() + pt;
        boolean any = false;
        int drawn = 0;
        BlockPos.MutableBlockPos lp = new BlockPos.MutableBlockPos();
        for (Drill d : drills) {
            float a = t - d.start;
            if (a >= EarthDrill.IMPACT) continue;
            double far = (d.cx - c.x) * (d.cx - c.x) + (d.cz - c.z) * (d.cz - c.z);
            if (far > 256.0D * 256.0D) continue;
            layout(d, a);
            int coreLight = LevelRenderer.getLightColor(mc.level, lp.set(d.cx, d.cy, d.cz));
            for (int i = 0; i < d.n && drawn < DRAW_CAP; i++) {
                float s = d.scale[i];
                if (s <= 0.02f) continue;
                float x = d.px[i], y = d.py[i], z = d.pz[i];
                int light = Math.abs(y - d.cy) < d.br * 1.5f && a > 40f ? coreLight : LevelRenderer.getLightColor(mc.level, lp.set(x, y, z));
                ps.pushPose();
                ps.translate(x - c.x, y - c.y, z - c.z);
                ps.mulPose(Axis.YP.rotationDegrees(d.yaw[i]));
                ps.mulPose(Axis.XP.rotationDegrees(d.pitch[i]));
                ps.scale(s, s, s);
                ps.translate(-0.5D, -0.5D, -0.5D);
                br.renderSingleBlock(d.state[i], ps, buf, light, OverlayTexture.NO_OVERLAY);
                ps.popPose();
                drawn++;
            }
            any = true;
        }
        for (Bit b : bits) {
            if (drawn >= DRAW_CAP) break;
            double x = Mth.lerp(pt, b.px, b.x), y = Mth.lerp(pt, b.py, b.y), z = Mth.lerp(pt, b.pz, b.z);
            float age = t - b.start;
            float sc = b.size * (1f - Fx.smooth((age - b.life + 8f) / 8f));
            if (sc <= 0.01f) continue;
            ps.pushPose();
            ps.translate(x - c.x, y - c.y, z - c.z);
            ps.mulPose(Axis.XP.rotationDegrees(age * b.spin));
            ps.mulPose(Axis.ZP.rotationDegrees(age * b.spin * 0.7f));
            ps.scale(sc, sc, sc);
            ps.translate(-0.5D, -0.5D, -0.5D);
            br.renderSingleBlock(b.state, ps, buf, LevelRenderer.getLightColor(mc.level, lp.set(x, y, z)), OverlayTexture.NO_OVERLAY);
            ps.popPose();
            drawn++;
            any = true;
        }
        return any;
    }
}
