package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trueoneabove.Packets;
import com.trueoneabove.Platform;
import com.trueoneabove.ability.Purple;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Purple on this client: Blue (a knot of blue light dragging the world into it), Red in the hand and in flight, the
 * two circling, merging into Hollow Purple and the sphere it erases, the smaller purple, and the purple shot.
 */
final class PurpleClient extends Part {
    private static final int MOTES = Platform.ANDROID ? 10 : 18;
    private static final int MAX_BITS = Platform.ANDROID ? 60 : 140;

    // palettes
    private static final float[] BLUE_CORE = {0.85f, 0.95f, 1f}, BLUE_IN = {0.3f, 0.55f, 1f}, BLUE_OUT = {0.08f, 0.22f, 1f};
    private static final float[] RED_CORE = {1f, 0.9f, 0.85f}, RED_IN = {1f, 0.2f, 0.12f}, RED_OUT = {0.85f, 0.04f, 0.04f};
    private static final float[] VIO_CORE = {1f, 0.9f, 1f}, VIO_IN = {0.72f, 0.32f, 1f}, VIO_OUT = {0.45f, 0.08f, 0.9f};

    private static final class BlueV {
        double px, py, pz, x, y, z;
        int seen, state, age, endAt = -1, why;

        BlueV(double x, double y, double z, int t) { this.px = this.x = x; this.py = this.y = y; this.pz = this.z = z; this.seen = t; }

        Vec3 at(float t) {
            float u = Fx.clamp01((t - seen) / 2f);
            return new Vec3(Mth.lerp(u, px, x), Mth.lerp(u, py, y), Mth.lerp(u, pz, z));
        }
    }

    private static final class Bit {
        final BlockState state;
        final float x, y, z;
        final int owner, at;
        final float spin;

        Bit(BlockState state, float x, float y, float z, int owner, int at, float spin) {
            this.state = state; this.x = x; this.y = y; this.z = z; this.owner = owner; this.at = at; this.spin = spin;
        }
    }

    private static final class Charge {
        final int start;
        int fullAt = -1, shotAt = -1;

        Charge(int start) { this.start = start; }
    }

    private static final class Flight {
        final Vec3 from, dir;
        final float power;
        final int start;

        Flight(Vec3 from, Vec3 dir, float power, int start) { this.from = from; this.dir = dir; this.power = power; this.start = start; }
    }

    private static final class Burst {
        final float x, y, z, r;
        final int at;
        final boolean violet;

        Burst(float x, float y, float z, float r, int at, boolean violet) { this.x = x; this.y = y; this.z = z; this.r = r; this.at = at; this.violet = violet; }
    }

    private static final class Hollow {
        final int entity, at;
        final boolean full;
        final float cx, cy, cz, r, power, bx, by, bz, rx, ry, rz;
        final List<float[]> strikes = new ArrayList<>();
        final List<Bit> lifted = new ArrayList<>();

        Hollow(int entity, int at, boolean full, float cx, float cy, float cz, float r, float power,
               float bx, float by, float bz, float rx, float ry, float rz) {
            this.entity = entity; this.at = at; this.full = full; this.cx = cx; this.cy = cy; this.cz = cz; this.r = r; this.power = power;
            this.bx = bx; this.by = by; this.bz = bz; this.rx = rx; this.ry = ry; this.rz = rz;
        }
    }

    private static final class ShotV {
        final Vec3 from, dir;
        final int start;
        int endAt = -1;

        ShotV(Vec3 from, Vec3 dir, int start) { this.from = from; this.dir = dir; this.start = start; }
    }

    private final Map<Integer, BlueV> blues = new HashMap<>();
    private final List<Bit> bits = new ArrayList<>();
    private final Map<Integer, Charge> charges = new HashMap<>();
    private final Map<Integer, Flight> flights = new HashMap<>();
    private final List<Burst> bursts = new ArrayList<>();
    private final List<Hollow> hollows = new ArrayList<>();
    private final Map<Integer, ShotV> shots = new HashMap<>();

    private static int now() { return AbilityClient.tick; }

    @Override
    public void fx(Packets.AbilityFx m) {
        int t = now();
        switch (m.kind) {
            case Purple.FX_BLUE -> {
                BlueV b = blues.get(m.entity);
                if (b == null || b.endAt >= 0) {
                    b = new BlueV(m.x, m.y, m.z, t);
                    blues.put(m.entity, b);
                } else {
                    Vec3 cur = b.at(t);
                    b.px = cur.x; b.py = cur.y; b.pz = cur.z;
                    b.x = m.x; b.y = m.y; b.z = m.z;
                    b.seen = t;
                }
                if (m.f.length >= 2) { b.state = (int) m.f[0]; b.age = (int) m.f[1]; }
            }
            case Purple.FX_BLUE_END -> {
                BlueV b = blues.get(m.entity);
                if (b == null) break;
                b.why = m.f.length > 0 ? (int) m.f[0] : Purple.GONE;
                if (b.why == Purple.MERGED) blues.remove(m.entity);
                else { b.x = m.x; b.y = m.y; b.z = m.z; b.endAt = t; }
            }
            case Purple.FX_EAT -> {
                for (int i = 0; i < m.l.length && i < m.n.length && bits.size() < MAX_BITS; i++) {
                    BlockPos bp = BlockPos.of(m.l[i]);
                    bits.add(new Bit(Block.stateById(m.n[i]), bp.getX() + 0.5f, bp.getY() + 0.5f, bp.getZ() + 0.5f, m.entity, t,
                            Draw.hash(m.l[i]) - 0.5f));
                }
            }
            case Purple.FX_RED_CHARGE -> charges.put(m.entity, new Charge(t));
            case Purple.FX_RED_FULL -> {
                Charge c = charges.get(m.entity);
                if (c != null) c.fullAt = t;
            }
            case Purple.FX_SHOT_FORM -> {
                Charge c = charges.get(m.entity);
                if (c != null) c.shotAt = t;
            }
            case Purple.FX_RED_FIRE -> {
                charges.remove(m.entity);
                if (m.f.length >= 4) flights.put(m.entity, new Flight(new Vec3(m.x, m.y, m.z), new Vec3(m.f[0], m.f[1], m.f[2]), m.f[3], t));
            }
            case Purple.FX_RED_END -> {
                flights.remove(m.entity);
                if (m.f.length >= 1 && m.f[0] > 0f) {
                    bursts.add(new Burst((float) m.x, (float) m.y, (float) m.z, m.f[0], t, false));
                    AbilityClient.punch(new Vec3(m.x, m.y, m.z), 0.7f + 0.3f * (m.f.length > 1 ? m.f[1] : 0f), 0.3f, 90f, 0, 1f, 0.6f, 0.5f);
                }
            }
            case Purple.FX_SMALL -> {
                AbilityClient.punch(new Vec3(m.x, m.y, m.z), 1.1f, 0.5f, 150f, Purple.SMALL_BOOM, 0.85f, 0.6f, 1f);
                if (m.f.length >= 5) {
                    hollows.add(new Hollow(m.entity, t, false, (float) m.x, (float) m.y, (float) m.z, m.f[0], m.f[1],
                            (float) m.x, (float) m.y, (float) m.z, m.f[2], m.f[3], m.f[4]));
                }
            }
            case Purple.FX_PURPLE -> {
                Vec3 pc = new Vec3(m.x, m.y, m.z);
                AbilityClient.rumble(pc, 0.5f, 170f, Purple.MERGE, Purple.DETONATE - Purple.MERGE);
                AbilityClient.punch(pc, 2.7f, 1f, 300f, Purple.DETONATE, 0.9f, 0.7f, 1f);
                AbilityClient.rumble(pc, 1.2f, 320f, Purple.DETONATE, 130);
                if (m.f.length >= 7) {
                    hollows.add(new Hollow(m.entity, t, true, (float) m.x, (float) m.y, (float) m.z, m.f[0], 1f,
                            m.f[1], m.f[2], m.f[3], m.f[4], m.f[5], m.f[6]));
                }
            }
            case Purple.FX_STRIKE -> {
                Hollow h = fullOf(m.entity);
                if (h != null) h.strikes.add(new float[]{(float) m.x, (float) m.y, (float) m.z, t});
            }
            case Purple.FX_LIFT -> {
                Hollow h = fullOf(m.entity);
                if (h == null) break;
                for (int i = 0; i < m.l.length && i < m.n.length; i++) {
                    BlockPos bp = BlockPos.of(m.l[i]);
                    h.lifted.add(new Bit(Block.stateById(m.n[i]), bp.getX() + 0.5f, bp.getY() + 0.5f, bp.getZ() + 0.5f, m.entity, t,
                            Draw.hash(m.l[i] * 31L)));
                }
            }
            case Purple.FX_SHOT_FIRE -> {
                AbilityClient.punch(new Vec3(m.x, m.y, m.z), 1.0f, 0.4f, 120f, 0, 0.8f, 0.6f, 1f);
                charges.remove(m.entity);
                if (m.f.length >= 3) shots.put(m.entity, new ShotV(new Vec3(m.x, m.y, m.z), new Vec3(m.f[0], m.f[1], m.f[2]), t));
            }
            case Purple.FX_SHOT_END -> {
                ShotV s = shots.get(m.entity);
                if (s != null && s.endAt < 0) s.endAt = t;
                bursts.add(new Burst((float) m.x, (float) m.y, (float) m.z, 6f, t, true));
            }
            case Purple.FX_CANCEL -> {
                charges.remove(m.entity);
                flights.remove(m.entity);
                hollows.removeIf(h -> h.entity == m.entity && t - h.at < (h.full ? Purple.DETONATE : Purple.SMALL_BOOM));
            }
            default -> { }
        }
    }

    private Hollow fullOf(int entity) {
        for (int i = hollows.size() - 1; i >= 0; i--) {
            Hollow h = hollows.get(i);
            if (h.full && h.entity == entity) return h;
        }
        return null;
    }

    @Override
    public void tick(Minecraft mc) {
        int t = now();
        blues.values().removeIf(b -> (b.endAt >= 0 && t - b.endAt > 12) || t - b.seen > 60);
        bits.removeIf(b -> t - b.at > 14);
        charges.values().removeIf(c -> t - c.start > 1300);
        flights.values().removeIf(f -> t - f.start > 40);
        bursts.removeIf(b -> t - b.at > 24);
        hollows.removeIf(h -> t - h.at > (h.full ? Purple.END : Purple.SMALL_END) + 4);
        shots.values().removeIf(s -> (s.endAt >= 0 && t - s.endAt > 2) || t - s.start > 80);
        if (mc.player != null) {
            for (Hollow h : hollows) {
                if (h.full && h.entity == mc.player.getId() && t - h.at < Purple.DETONATE + 12) mc.player.setDeltaMovement(Vec3.ZERO);
            }
        }
    }

    @Override
    public boolean active() {
        return !blues.isEmpty() || !bits.isEmpty() || !charges.isEmpty() || !flights.isEmpty() || !bursts.isEmpty()
                || !hollows.isEmpty() || !shots.isEmpty();
    }

    @Override
    public void clear() {
        blues.clear();
        bits.clear();
        charges.clear();
        flights.clear();
        bursts.clear();
        hollows.clear();
        shots.clear();
    }

    private static Vec3 hand(Entity e, float pt) {
        return e.getEyePosition(pt).add(e.getViewVector(pt).scale(1.1D)).add(0.0D, -0.3D, 0.0D);
    }

    // ------------------------------------------------------------------ the orbs

    /** A knot of light in one palette: s is its size, spin its turn. */
    private static void orb(VertexConsumer add, Matrix4f m, float x, float y, float z, float s, float spin,
                            float[] core, float[] in, float[] out, float a) {
        Draw.flare(add, m, x, y, z, 1.1f * s, core[0], core[1], core[2], 0.95f * a);
        Draw.glow(add, m, x, y, z, 2.2f * s, in[0], in[1], in[2], 0.8f * a);
        Draw.glow(add, m, x, y, z, 4.2f * s, out[0], out[1], out[2], 0.45f * a);
        Draw.glow(add, m, x, y, z, 8f * s, out[0], out[1], out[2], 0.16f * a);
        for (int k = 0; k < 3; k++) {
            float tilt = k * 1.05f + spin * 0.3f;
            Draw.ring(add, m, x, y, z, Mth.cos(tilt), 0.5f, Mth.sin(tilt), s * (1.4f + 0.25f * k), spin * (k + 1), in[0], in[1], in[2], 0.6f * a);
        }
    }

    /** Streaks of light falling into a point from all round. */
    private static void inflow(VertexConsumer add, Matrix4f m, float x, float y, float z, float reach, float age, float[] col, float a, int n) {
        for (int i = 0; i < n; i++) {
            float s = (age * 0.035f + Draw.hash(i * 131L)) % 1f;
            float th = Draw.hash(i * 977L) * Mth.TWO_PI + age * 0.06f, ph = (Draw.hash(i * 37L) - 0.5f) * 2.4f;
            float d = reach * (1f - s), d2 = reach * Math.max(0f, 1f - s - 0.12f);
            float cx = Mth.cos(th) * Mth.cos(ph), cy = Mth.sin(ph), cz = Mth.sin(th) * Mth.cos(ph);
            Draw.line(add, m, x + cx * d, y + cy * d, z + cz * d, x + cx * d2, y + cy * d2, z + cz * d2, 0.12f + 0.1f * s,
                    col[0], col[1], col[2], a * s);
        }
    }

    // ------------------------------------------------------------------ light

    @Override
    public void render(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Draw.axes(cam);
        Vec3 cp = cam.getPosition();
        Matrix4f m = ps.last().pose();
        VertexConsumer add = buf.getBuffer(FxRenderTypes.GATE_ADD);
        VertexConsumer core = buf.getBuffer(FxRenderTypes.CORE);
        float t = now() + pt;

        for (Map.Entry<Integer, BlueV> e : blues.entrySet()) {
            BlueV b = e.getValue();
            Vec3 p = b.at(t);
            float fade = 1f, s;
            boolean ready = (b.state & Purple.READY) != 0;
            float k = ready ? 1f : Fx.clamp01((b.age + (t - b.seen)) / Purple.BLUE_CHARGE);
            s = 0.7f + 0.8f * k;
            if (b.endAt >= 0) {
                float u = Fx.clamp01((t - b.endAt) / 10f);
                if (b.why == Purple.TO_HAND) {
                    Entity who = mc.level.getEntity(e.getKey());
                    if (who != null) p = new Vec3(b.x, b.y, b.z).lerp(hand(who, pt), Fx.smooth(u));
                    s *= 1f - 0.5f * u;
                } else {
                    s *= 1f + 0.6f * u;
                    fade = 1f - u;
                }
            }
            float x = (float) (p.x - cp.x), y = (float) (p.y - cp.y), z = (float) (p.z - cp.z);
            orb(add, m, x, y, z, s, t * 0.25f, BLUE_CORE, BLUE_IN, BLUE_OUT, fade);
            Draw.ball(core, m, x, y, z, 0.18f * s, 0.02f, 0.03f, 0.08f);
            inflow(add, m, x, y, z, (float) Purple.PULL_RADIUS * (0.6f + 0.4f * k), t, BLUE_IN, 0.55f * fade, MOTES);
            if (ready) {
                float pulse = (t % 20f) / 20f;
                Draw.ring(add, m, x, y, z, Draw.lx, Draw.ly, Draw.lz, s * (1.5f + 5f * pulse), 0f, 0.6f, 0.8f, 1f, 0.6f * (1f - pulse) * fade);
            }
        }

        for (Map.Entry<Integer, Charge> e : charges.entrySet()) {
            Entity who = mc.level.getEntity(e.getKey());
            if (who == null) continue;
            Charge c = e.getValue();
            float age = t - c.start, k = Fx.clamp01(age / Purple.RED_FULL);
            Vec3 h = hand(who, pt);
            float x = (float) (h.x - cp.x), y = (float) (h.y - cp.y), z = (float) (h.z - cp.z);
            if (c.shotAt >= 0) {
                // Blue home again: the two circle each other in the hand and fold into purple
                float u = Fx.clamp01((t - c.shotAt) / Purple.SHOT_FORM), rad = 1.3f * (1f - Fx.smooth(u)), th = t * (0.3f + 0.6f * u);
                float ox = Mth.cos(th) * rad, oz = Mth.sin(th) * rad, oy = Mth.sin(th * 0.5f) * rad * 0.3f;
                orb(add, m, x + ox, y + oy, z + oz, 0.35f * (1f - u), t * 0.4f, BLUE_CORE, BLUE_IN, BLUE_OUT, 1f - u * 0.7f);
                orb(add, m, x - ox, y - oy, z - oz, 0.35f * (1f - u), -t * 0.4f, RED_CORE, RED_IN, RED_OUT, 1f - u * 0.7f);
                float vs = 0.2f + 0.7f * Fx.smooth(u);
                orb(add, m, x, y, z, vs, t * 0.3f, VIO_CORE, VIO_IN, VIO_OUT, 0.3f + 0.7f * u);
                if (u >= 1f) {
                    float flick = 0.8f + 0.2f * Mth.sin(t * 1.3f);
                    Draw.flare(add, m, x, y, z, 1.4f * flick, 1f, 0.85f, 1f, 0.8f);
                }
                continue;
            }
            float s = 0.25f + 0.45f * k;
            orb(add, m, x, y, z, s, -t * 0.3f, RED_CORE, RED_IN, RED_OUT, 0.6f + 0.4f * k);
            for (int i = 0; i < 8; i++) {
                float sp = (age * 0.05f + i * 0.125f) % 1f, a = i * 2.39996f + age * 0.08f, d = (1f - sp) * 1.8f;
                Draw.flare(add, m, x + Mth.cos(a) * d, y + Mth.sin(a * 1.3f) * d * 0.6f, z + Mth.sin(a) * d, 0.08f, 1f, 0.4f, 0.3f, 0.9f * sp);
            }
            if (c.fullAt >= 0) {
                float burst = Fx.clamp01((t - c.fullAt) / 12f);
                if (burst < 1f) Draw.ring(add, m, x, y, z, Draw.lx, Draw.ly, Draw.lz, 0.5f + 3f * Fx.easeOutCubic(burst), 0f, 1f, 0.3f, 0.2f, 0.9f * (1f - burst));
            }
        }

        for (Flight f : flights.values()) {
            float age = t - f.start;
            double d = Math.min(Purple.RED_SPEED * age, Purple.RED_RANGE);
            Vec3 p = f.from.add(f.dir.scale(d));
            float x = (float) (p.x - cp.x), y = (float) (p.y - cp.y), z = (float) (p.z - cp.z);
            float dx = (float) f.dir.x, dy = (float) f.dir.y, dz = (float) f.dir.z;
            orb(add, m, x, y, z, 0.4f + 0.5f * f.power, t * 0.5f, RED_CORE, RED_IN, RED_OUT, 1f);
            Draw.line(add, m, x - dx * 8f, y - dy * 8f, z - dz * 8f, x, y, z, 0.9f * f.power + 0.3f, 1f, 0.15f, 0.1f, 0.5f);
            Draw.line(add, m, x - dx * 3f, y - dy * 3f, z - dz * 3f, x, y, z, 0.35f, 1f, 0.8f, 0.7f, 0.8f);
        }

        for (Burst b : bursts) {
            float u = Fx.clamp01((t - b.at) / 22f), e = Fx.easeOutCubic(u);
            float x = b.x - (float) cp.x, y = b.y - (float) cp.y, z = b.z - (float) cp.z;
            float[] in = b.violet ? VIO_IN : RED_IN, out = b.violet ? VIO_OUT : RED_OUT;
            Draw.streaks(add, m, x, y, z, 16, b.r * 3.5f, u, 0.5f, false, 2713L + (long) b.at, in[0], in[1], in[2], 0.9f);
            Draw.flare(add, m, x, y, z, b.r * (1.5f + 1.5f * e), 1f, 0.9f, 0.85f, 1f - u);
            Draw.glow(add, m, x, y, z, b.r * (2.5f + 3f * e), in[0], in[1], in[2], 0.8f * (1f - u));
            Draw.glow(add, m, x, y, z, b.r * (5f + 5f * e), out[0], out[1], out[2], 0.4f * (1f - u));
            Draw.ring(add, m, x, y, z, 0f, 1f, 0f, b.r * (1f + 3f * e), 0f, in[0], in[1], in[2], 0.8f * (1f - u));
            Draw.ring(add, m, x, y, z, Draw.lx, Draw.ly, Draw.lz, b.r * (0.8f + 2.4f * e), u, out[0], out[1], out[2], 0.7f * (1f - u));
        }

        for (Hollow h : hollows) {
            if (h.full) drawFull(add, core, m, cp, h, t - h.at, t);
            else drawSmall(add, core, m, cp, h, t - h.at, t);
        }

        for (ShotV s : shots.values()) {
            float age = t - s.start;
            double d = Math.min(Purple.SHOT_SPEED * age, Purple.SHOT_RANGE);
            Vec3 p = s.from.add(s.dir.scale(d));
            float x = (float) (p.x - cp.x), y = (float) (p.y - cp.y), z = (float) (p.z - cp.z);
            float dx = (float) s.dir.x, dy = (float) s.dir.y, dz = (float) s.dir.z;
            float r = (float) Purple.SHOT_RADIUS;
            if (p.distanceToSqr(cp) > (r + 1.0D) * (r + 1.0D)) Draw.ball(core, m, x, y, z, r * 0.7f, 0.02f, 0f, 0.04f);
            orb(add, m, x, y, z, r * 0.9f, t * 0.4f, VIO_CORE, VIO_IN, VIO_OUT, 1f);
            Draw.ring(add, m, x, y, z, dx, dy, dz, r * 1.4f, t * 0.3f, 1f, 0.85f, 1f, 0.8f);
            // the bore it leaves: rings fading out behind it
            for (int k = 1; k <= 8; k++) {
                float back = k * 2f;
                if (back > d) break;
                Draw.ring(add, m, x - dx * back, y - dy * back, z - dz * back, dx, dy, dz, r * (1.6f + 0.1f * k), t * 0.1f + k,
                        VIO_IN[0], VIO_IN[1], VIO_IN[2], 0.5f * (1f - k / 9f));
            }
            Draw.line(add, m, x - dx * 14f, y - dy * 14f, z - dz * 14f, x, y, z, r * 1.6f, VIO_OUT[0], VIO_OUT[1], VIO_OUT[2], 0.35f);
        }
    }

    /** The smaller purple: Red runs into Blue, they whirl together and burst. */
    private static void drawSmall(VertexConsumer add, VertexConsumer core, Matrix4f m, Vec3 cp, Hollow h, float a, float t) {
        float x = h.cx - (float) cp.x, y = h.cy - (float) cp.y, z = h.cz - (float) cp.z;
        if (a < Purple.SMALL_BOOM) {
            float u = Fx.smooth(a / Purple.SMALL_BOOM), rad = 2.5f * (1f - u), th = a * (0.25f + 0.5f * u);
            float in = Fx.clamp01(a / 8f);
            float rx = Mth.lerp(in, h.rx - (float) cp.x, x - Mth.cos(th) * rad), ry = Mth.lerp(in, h.ry - (float) cp.y, y), rz = Mth.lerp(in, h.rz - (float) cp.z, z - Mth.sin(th) * rad);
            orb(add, m, x + Mth.cos(th) * rad, y, z + Mth.sin(th) * rad, 0.9f * (1f - 0.5f * u), t * 0.4f, BLUE_CORE, BLUE_IN, BLUE_OUT, 1f);
            orb(add, m, rx, ry, rz, 0.8f * (1f - 0.5f * u), -t * 0.4f, RED_CORE, RED_IN, RED_OUT, 1f);
            orb(add, m, x, y, z, 0.3f + h.r * 0.12f * u, t * 0.3f, VIO_CORE, VIO_IN, VIO_OUT, u);
            inflow(add, m, x, y, z, h.r, a, VIO_IN, 0.5f * u, MOTES);
            return;
        }
        float b = a - Purple.SMALL_BOOM, u = Fx.clamp01(b / 12f), e = Fx.easeOutExpo(u), fade = 1f - Fx.clamp01(b / (Purple.SMALL_END - Purple.SMALL_BOOM));
        float reach = h.r * 1.5f * e;
        Draw.streaks(add, m, x, y, z, 30, h.r * 1.6f, Fx.clamp01(b / 24f), 1.6f, false, 1201L, 0.8f, 0.5f, 1f, 0.9f);
        Draw.flare(add, m, x, y, z, h.r * 2f * (1f - u) + 1f, 1f, 0.95f, 1f, 1f - u);
        Draw.glow(add, m, x, y, z, reach * 1.6f + 2f, VIO_IN[0], VIO_IN[1], VIO_IN[2], 0.7f * fade);
        Draw.glow(add, m, x, y, z, reach * 3f + 4f, VIO_OUT[0], VIO_OUT[1], VIO_OUT[2], 0.35f * fade);
        shell(add, m, x, y, z, reach, b * 0.02f, 0.8f * fade, 5);
        if ((cp.x - h.cx) * (cp.x - h.cx) + (cp.y - h.cy) * (cp.y - h.cy) + (cp.z - h.cz) * (cp.z - h.cz) > (reach + 1.5D) * (reach + 1.5D)) {
            float dark = h.r * 0.85f * e * (1f - Fx.smooth((b - 10f) / 30f));
            if (dark > 0.05f) Draw.ball(core, m, x, y, z, dark, 0.03f, 0f, 0.06f);
        }
    }

    /** A sphere drawn as rings: latitudes round y, and a few meridians. */
    private static void shell(VertexConsumer add, Matrix4f m, float x, float y, float z, float r, float spin, float a, int lat) {
        if (r < 0.3f || a <= 0.004f) return;
        for (int i = 0; i < lat; i++) {
            float ph = ((i + 0.5f) / lat - 0.5f) * Mth.PI;
            float rr = r * Mth.cos(ph);
            Draw.ring(add, m, x, y + r * Mth.sin(ph), z, 0f, 1f, 0f, rr, spin * (i % 2 == 0 ? 1f : -1f), VIO_IN[0], VIO_IN[1], VIO_IN[2], a);
        }
        for (int i = 0; i < 3; i++) {
            float th = i * Mth.PI / 3f + spin;
            Draw.ring(add, m, x, y, z, Mth.cos(th), 0f, Mth.sin(th), r, 0f, VIO_OUT[0], VIO_OUT[1], VIO_OUT[2], a * 0.8f);
        }
    }

    /** Where Blue and Red are, a ticks in: rising from where they met, circling ever tighter round the centre. */
    private static float[] pair(Hollow h, float a) {
        float mx, my, mz, rad, th;
        if (a < Purple.SWIRL_END) {
            float u = Fx.smooth(a / Purple.SWIRL_END);
            mx = Mth.lerp(u, h.bx, h.cx); my = Mth.lerp(u, h.by, h.cy); mz = Mth.lerp(u, h.bz, h.cz);
            rad = Mth.lerp(u, 4f, 3.5f);
            th = a * 0.08f;
        } else {
            float u = Fx.smooth((a - Purple.SWIRL_END) / (Purple.MERGE - Purple.SWIRL_END));
            mx = h.cx; my = h.cy; mz = h.cz;
            rad = 3.5f * (1f - u);
            float b = a - Purple.SWIRL_END;
            th = a * 0.08f + b * b * 0.0035f;
        }
        float ox = Mth.cos(th) * rad, oy = Mth.sin(th * 0.5f) * rad * 0.3f, oz = Mth.sin(th) * rad;
        return new float[]{mx + ox, my + oy, mz + oz, mx - ox, my - oy, mz - oz};
    }

    private static void drawFull(VertexConsumer add, VertexConsumer core, Matrix4f m, Vec3 cp, Hollow h, float a, float t) {
        float x = h.cx - (float) cp.x, y = h.cy - (float) cp.y, z = h.cz - (float) cp.z;
        // violet lightning strikes round it
        for (float[] s : h.strikes) {
            float sa = t - s[3];
            if (sa < 0f || sa > 8f) continue;
            float fade = 1f - sa / 8f;
            float px = x, py = y, pz = z;
            float gx = s[0] - (float) cp.x, gy = s[1] - (float) cp.y, gz = s[2] - (float) cp.z;
            long seed = (long) (s[0] * 13f) * 31L + (long) (s[2] * 7f);
            for (int k = 1; k <= 8; k++) {
                float u = k / 8f, j = k == 8 ? 0f : 2.2f * (1f - u * 0.5f);
                float qx = Mth.lerp(u, x, gx) + (Draw.hash(seed + k) - 0.5f) * j, qy = Mth.lerp(u, y, gy) + (Draw.hash(seed + k + 50L) - 0.5f) * j * 0.5f,
                        qz = Mth.lerp(u, z, gz) + (Draw.hash(seed + k + 99L) - 0.5f) * j;
                Draw.line(add, m, px, py, pz, qx, qy, qz, 0.35f, 1f, 0.85f, 1f, fade);
                Draw.line(add, m, px, py, pz, qx, qy, qz, 1.2f, VIO_IN[0], VIO_IN[1], VIO_IN[2], 0.5f * fade);
                px = qx; py = qy; pz = qz;
            }
            Draw.flare(add, m, gx, gy + 0.5f, gz, 3f * fade + 1f, 1f, 0.85f, 1f, fade);
            Draw.ring(add, m, gx, gy + 0.2f, gz, 0f, 1f, 0f, 2f + 4f * (1f - fade), 0f, VIO_IN[0], VIO_IN[1], VIO_IN[2], fade);
        }
        if (a < Purple.MERGE) {
            float[] p = pair(h, a);
            float grow = 1f + 0.5f * Fx.smooth(a / Purple.MERGE);
            float bx = p[0] - (float) cp.x, by = p[1] - (float) cp.y, bz = p[2] - (float) cp.z;
            float rx = p[3] - (float) cp.x, ry = p[4] - (float) cp.y, rz = p[5] - (float) cp.z;
            orb(add, m, bx, by, bz, 1.2f * grow, t * 0.3f, BLUE_CORE, BLUE_IN, BLUE_OUT, 1f);
            orb(add, m, rx, ry, rz, 1.1f * grow, -t * 0.3f, RED_CORE, RED_IN, RED_OUT, 1f);
            // their trails
            for (int k = 1; k <= 6; k++) {
                float[] q = pair(h, Math.max(0f, a - k * 1.2f));
                float f = 0.35f * (1f - k / 7f);
                Draw.glow(add, m, q[0] - (float) cp.x, q[1] - (float) cp.y, q[2] - (float) cp.z, 2f * grow, BLUE_IN[0], BLUE_IN[1], BLUE_IN[2], f);
                Draw.glow(add, m, q[3] - (float) cp.x, q[4] - (float) cp.y, q[5] - (float) cp.z, 2f * grow, RED_IN[0], RED_IN[1], RED_IN[2], f);
            }
            if (a > Purple.SWIRL_END) {
                float u = Fx.clamp01((a - Purple.SWIRL_END) / (Purple.MERGE - Purple.SWIRL_END));
                float flick = 0.5f + 0.5f * Mth.sin(t * 2.1f);
                Draw.line(add, m, bx, by, bz, rx, ry, rz, 0.3f + 0.5f * u, VIO_CORE[0], VIO_CORE[1], VIO_CORE[2], 0.4f + 0.5f * flick * u);
                Draw.glow(add, m, x, y, z, 4f + 10f * u, VIO_IN[0], VIO_IN[1], VIO_IN[2], 0.5f * u);
                inflow(add, m, x, y, z, 14f, a, VIO_IN, 0.6f * u, MOTES);
            }
            return;
        }
        float camD = (float) Math.sqrt((cp.x - h.cx) * (cp.x - h.cx) + (cp.y - h.cy) * (cp.y - h.cy) + (cp.z - h.cz) * (cp.z - h.cz));
        if (a < Purple.DETONATE) {
            // the merge: a flash, then the void at its heart, swelling, the world lifting into it
            float fl = 1f - Fx.clamp01((a - Purple.MERGE) / 14f);
            if (fl > 0f) {
                Draw.flare(add, m, x, y, z, 6f + 30f * (1f - fl), 1f, 1f, 1f, fl);
                Draw.ring(add, m, x, y, z, Draw.lx, Draw.ly, Draw.lz, 24f * fl + 0.5f, 0f, VIO_IN[0], VIO_IN[1], VIO_IN[2], fl);
            }
            float u = Fx.smooth((a - Purple.MERGE) / (Purple.DETONATE - Purple.MERGE));
            float r = 1f + 4f * Fx.easeOutCubic((a - Purple.MERGE) / (Purple.VOID_END - Purple.MERGE + 30f)) + 1.5f * u;
            if (camD > r + 1f) Draw.ball(core, m, x, y, z, r, 0.02f, 0f, 0.05f);
            Draw.glow(add, m, x, y, z, r * 3f, VIO_CORE[0], VIO_CORE[1], VIO_CORE[2], 0.5f);
            Draw.glow(add, m, x, y, z, r * 5f, VIO_IN[0], VIO_IN[1], VIO_IN[2], 0.6f);
            Draw.glow(add, m, x, y, z, r * 10f, VIO_OUT[0], VIO_OUT[1], VIO_OUT[2], 0.3f + 0.2f * u);
            Draw.glow(add, m, x, y, z, h.r * 1.5f, VIO_OUT[0], VIO_OUT[1], VIO_OUT[2], 0.12f * u);
            for (int k = 0; k < 4; k++) {
                float tilt = k * 0.8f + t * 0.01f;
                Draw.ring(add, m, x, y, z, Mth.cos(tilt), 0.6f, Mth.sin(tilt), r * (1.6f + 0.4f * k), t * 0.08f * (k % 2 == 0 ? 1f : -1f),
                        VIO_IN[0], VIO_IN[1], VIO_IN[2], 0.7f);
            }
            inflow(add, m, x, y, z, 18f + 10f * u, a, VIO_IN, 0.7f, MOTES * 2);
            // arcs licking out of it
            for (int k = 0; k < 3; k++) {
                long seed = (long) (a / 3f) * 7L + k * 1013L;
                float th = Draw.hash(seed) * Mth.TWO_PI, ph = (Draw.hash(seed + 1L) - 0.5f) * 2f, len = r * (2f + 2f * Draw.hash(seed + 2L));
                float ex = x + Mth.cos(th) * Mth.cos(ph) * len, ey = y + Mth.sin(ph) * len, ez = z + Mth.sin(th) * Mth.cos(ph) * len;
                Draw.line(add, m, x, y, z, ex, ey, ez, 0.25f, 1f, 0.85f, 1f, 0.8f);
            }
            if (a > Purple.DETONATE - 20) {
                float w = (a - (Purple.DETONATE - 20)) / 20f;
                Draw.flare(add, m, x, y, z, r * (2f + 4f * w), 1f, 0.9f, 1f, w);
            }
            return;
        }
        // detonation: a sphere of the world erased
        float b = a - Purple.DETONATE;
        float e = Fx.easeOutExpo(b / 18f), reach = h.r * e;
        float fl = 1f - Fx.clamp01(b / 16f);
        float fade = 1f - Fx.smooth((a - Purple.CINEMATIC) / (Purple.END - Purple.CINEMATIC));
        Draw.streaks(add, m, x, y, z, 60, h.r * 2.2f, Fx.clamp01(b / 46f), 3.2f, false, 8101L, 0.85f, 0.55f, 1f, 0.95f);
        Draw.streaks(add, m, x, y, z, 30, h.r * 1.5f, Fx.clamp01(b / 30f), 1.8f, false, 3307L, 1f, 0.9f, 1f, 0.9f);
        Draw.gwBurst(Draw.gw(), m, x, y, z, h.r * 1.1f, Fx.clamp01(b / 60f), 4409L, 0.75f, 0.5f, 1f, 1f);
        for (int k = 0; k < 6; k++) {
            if (b > 14f + k * 2f) break;
            float th = Draw.hash(500L + k) * Mth.TWO_PI, ph = (Draw.hash(600L + k) - 0.5f) * 1.6f;
            float len = h.r * (0.9f + 0.5f * Draw.hash(700L + k));
            Draw.bolt(add, m, x, y, z, x + Mth.cos(th) * Mth.cos(ph) * len, y + Mth.sin(ph) * len, z + Mth.sin(th) * Mth.cos(ph) * len,
                    9, 3f, 900L + k * 31L + (long) (b * 0.5f), 1.2f, VIO_IN[0], VIO_IN[1], VIO_IN[2], 1f - b / 20f);
        }
        if (fl > 0f) {
            Draw.flare(add, m, x, y, z, h.r * 2.5f * (0.4f + 0.6f * (1f - fl)), 1f, 0.95f, 1f, fl);
            Draw.glow(add, m, x, y, z, h.r * 4f, 1f, 0.8f, 1f, 0.8f * fl);
        }
        Draw.glow(add, m, x, y, z, reach * 1.5f + 4f, VIO_IN[0], VIO_IN[1], VIO_IN[2], 0.45f * fade);
        Draw.glow(add, m, x, y, z, reach * 3f + 8f, VIO_OUT[0], VIO_OUT[1], VIO_OUT[2], 0.25f * fade);
        shell(add, m, x, y, z, reach, b * 0.01f, 0.75f * fade, Platform.ANDROID ? 6 : 9);
        // the shockwave over the ground
        float wave = Fx.easeOutCubic(b / 50f);
        if (wave < 1f) {
            float gy = Math.min(h.by, h.cy) - (float) cp.y;
            Draw.ring(add, m, x, gy + 0.5f, z, 0f, 1f, 0f, h.r * (1f + 1.2f * wave), 0f, VIO_IN[0], VIO_IN[1], VIO_IN[2], 0.9f * (1f - wave));
        }
        // the void left behind, closing up as the world goes quiet
        float dark = reach * 0.97f * (1f - Fx.smooth((b - 40f) / 72f));
        if (dark > 0.1f && camD > dark + 1.5f) Draw.ball(core, m, x, y, z, dark, 0.02f, 0f, 0.05f);
        inflow(add, m, x, y, z, h.r, a, VIO_IN, 0.4f * fade, MOTES);
    }

    // ------------------------------------------------------------------ blocks

    @Override
    public boolean renderBlocks(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || (bits.isEmpty() && hollows.isEmpty())) return false;
        Vec3 cp = cam.getPosition();
        BlockRenderDispatcher br = mc.getBlockRenderer();
        BlockPos.MutableBlockPos lp = new BlockPos.MutableBlockPos();
        float t = now() + pt;
        boolean any = false;
        // ground torn into Blue
        for (Bit bit : bits) {
            BlueV b = blues.get(bit.owner);
            if (b == null) continue;
            Vec3 to = b.at(t);
            float u = Fx.clamp01((t - bit.at) / 14f), e = u * u;
            float sw = (1f - e) * 1.5f, th = u * 6f + bit.spin * 6f;
            float x = Mth.lerp(e, bit.x, (float) to.x) + Mth.cos(th) * sw, y = Mth.lerp(e, bit.y, (float) to.y), z = Mth.lerp(e, bit.z, (float) to.z) + Mth.sin(th) * sw;
            float s = 0.9f * (1f - 0.85f * e);
            block(ps, buf, br, cp, bit.state, x, y, z, s, (t - bit.at) * 25f * (bit.spin + 0.6f), LevelRenderer.getLightColor(mc.level, lp.set(x, y, z)));
            any = true;
        }
        // the world lifting into Hollow Purple, flung away when it goes off
        for (Hollow h : hollows) {
            if (!h.full || h.lifted.isEmpty()) continue;
            float a = t - h.at;
            if (a > Purple.DETONATE + 24) continue;
            for (Bit bit : h.lifted) {
                float la = t - bit.at;
                float th = bit.spin * Mth.TWO_PI + a * 0.03f * (1f + bit.spin), rad = 7f + 9f * bit.spin;
                float oy = (Draw.hash((long) (bit.spin * 1.0E6f)) - 0.5f) * 10f;
                float ox = h.cx + Mth.cos(th) * rad, oz = h.cz + Mth.sin(th) * rad, oyy = h.cy + oy;
                float u = Fx.smooth(la / 50f);
                float x = Mth.lerp(u, bit.x, ox), y = Mth.lerp(u, bit.y, oyy) + Mth.sin(u * Mth.PI) * 4f, z = Mth.lerp(u, bit.z, oz);
                float s = 0.95f;
                if (a > Purple.DETONATE) {
                    float b = a - Purple.DETONATE, f = Fx.clamp01(b / 24f);
                    float dx = x - h.cx, dy = y - h.cy, dz = z - h.cz, dl = Math.max(0.1f, Mth.sqrt(dx * dx + dy * dy + dz * dz));
                    x += dx / dl * b * 3f; y += dy / dl * b * 3f; z += dz / dl * b * 3f;
                    s *= 1f - f;
                }
                if (s <= 0.03f) continue;
                block(ps, buf, br, cp, bit.state, x, y, z, s, la * 8f * (bit.spin + 0.3f), LevelRenderer.getLightColor(mc.level, lp.set(x, y, z)));
                any = true;
            }
        }
        return any;
    }

    private static void block(PoseStack ps, MultiBufferSource.BufferSource buf, BlockRenderDispatcher br, Vec3 cp, BlockState st,
                              float x, float y, float z, float s, float spin, int light) {
        ps.pushPose();
        ps.translate(x - cp.x, y - cp.y, z - cp.z);
        ps.mulPose(Axis.YP.rotationDegrees(spin));
        ps.mulPose(Axis.XP.rotationDegrees(spin * 0.7f));
        ps.scale(s, s, s);
        ps.translate(-0.5D, -0.5D, -0.5D);
        br.renderSingleBlock(st, ps, buf, light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
    }
}
