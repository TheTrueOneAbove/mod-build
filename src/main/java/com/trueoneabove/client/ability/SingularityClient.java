package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trueoneabove.Packets;
import com.trueoneabove.ability.Singularity;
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

/** Singularity on this client: the violet star, and the ground it tears up and holds round itself. */
final class SingularityClient extends Part {
    private static final class Charge {
        final int start;
        int stage = 1, levelAt = -100;

        Charge(int start) { this.start = start; }
    }

    private static final class Orb {
        final double x, y, z, vx, vy, vz;
        final int stage, start;

        Orb(double x, double y, double z, double vx, double vy, double vz, int stage, int start) {
            this.x = x; this.y = y; this.z = z; this.vx = vx; this.vy = vy; this.vz = vz; this.stage = stage; this.start = start;
        }
    }

    /** A block torn up: from home (its own place) out to a spot in the shell round the star. */
    private static final class Rock {
        final BlockState state;
        final float hx, hy, hz;
        final float ox, oy, oz, orbitR, orbitA, orbitY, h, size, spinX, spinY;
        final float delay;

        Rock(BlockState state, BlockPos p, double cx, double cy, double cz, double sx, double sy, double sz, int r, float h, float h2) {
            this.state = state;
            this.hx = p.getX() + 0.5f; this.hy = p.getY() + 0.5f; this.hz = p.getZ() + 0.5f;
            this.h = h;
            // out from where the star landed, and up: a shell round the star, spread by the block's hash
            double dx = hx - cx, dy = hy - cy, dz = hz - cz, dl = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dl < 1.0E-3D) { dx = 0; dy = 1; dz = 0; dl = 1; }
            double ang = Math.atan2(dz, dx) + (h - 0.5D) * 0.44D;
            double elev = (h2 * 1.45D - 0.55D) * Math.PI * 0.5D;
            double dist = r * (0.85D + 0.65D * h);
            this.ox = (float) (sx - cx); this.oy = (float) (sy - cy); this.oz = (float) (sz - cz);
            this.orbitR = (float) (Math.cos(elev) * dist);
            this.orbitA = (float) ang;
            this.orbitY = (float) (Math.sin(elev) * dist);
            this.size = 0.85f + 0.35f * h;
            this.spinX = (h2 - 0.5f) * 14f;
            this.spinY = (h - 0.5f) * 18f;
            this.delay = h2 * 6f;
        }
    }

    private static final class Task {
        final int id, r, stage, start;
        final double cx, cy, cz, sx, sy, sz;
        final List<Rock> rocks = new ArrayList<>();
        int snap = -1, done = -1;
        boolean early;

        Task(int id, int r, int stage, int start, double cx, double cy, double cz, double sx, double sy, double sz) {
            this.id = id; this.r = r; this.stage = stage; this.start = start;
            this.cx = cx; this.cy = cy; this.cz = cz; this.sx = sx; this.sy = sy; this.sz = sz;
        }
    }

    private final Map<Integer, Charge> charges = new HashMap<>();
    private final Map<Integer, Orb> orbs = new HashMap<>();
    private final Map<Integer, Task> tasks = new HashMap<>();

    private static int now() { return AbilityClient.tick; }

    @Override
    public void fx(Packets.AbilityFx m) {
        int t = now();
        switch (m.kind) {
            case Singularity.FX_CHARGE -> charges.put(m.entity, new Charge(t));
            case Singularity.FX_LEVEL -> {
                Charge c = charges.get(m.entity);
                if (c != null && m.f.length > 0) { c.stage = (int) m.f[0]; c.levelAt = t; }
            }
            case Singularity.FX_CANCEL -> charges.remove(m.entity);
            case Singularity.FX_FIRE -> {
                charges.remove(m.entity);
                AbilityClient.accent(new Vec3(m.x, m.y, m.z), 4f, 0.7f, 0.5f, 1f, 0, com.trueoneabove.Sfx.HIT_ARCANE_S.get(), 1.2f, 0.8f);
                if (m.f.length >= 4 && m.n.length >= 1) orbs.put(m.n[0], new Orb(m.x, m.y, m.z, m.f[0], m.f[1], m.f[2], (int) m.f[3], t));
            }
            case Singularity.FX_LAND -> {
                AbilityClient.punch(new Vec3(m.x, m.y, m.z), 0.9f, 0.25f, 110f, 0, 0.7f, 0.5f, 1f);
                if (m.n.length < 2) return;
                orbs.remove(m.n[0]);
                if (m.n[1] < 0 || m.f.length < 4) return;
                double cx = m.x + 0.5D, cy = m.y + 0.5D, cz = m.z + 0.5D;
                Task k = new Task(m.n[0], m.n[1], Mth.clamp((int) m.f[3], 1, 3), t, cx, cy, cz, m.f[0], m.f[1], m.f[2]);
                for (int i = 0; i < m.l.length && i + 2 < m.n.length; i++) {
                    BlockPos p = BlockPos.of(m.l[i]);
                    float h = Draw.hash(m.l[i]), h2 = Draw.hash(m.l[i] * 31L + 7L);
                    k.rocks.add(new Rock(Block.stateById(m.n[i + 2]), p, cx, cy, cz, k.sx, k.sy, k.sz, k.r, h, h2));
                }
                tasks.put(k.id, k);
            }
            case Singularity.FX_SNAP -> {
                AbilityClient.punch(new Vec3(m.x, m.y, m.z), 1.1f, 0.3f, 130f, 0, 0.8f, 0.6f, 1f);
                if (m.n.length < 1) return;
                Task k = tasks.get(m.n[0]);
                if (k != null && k.snap < 0) { k.snap = t; k.early = m.f.length > 0 && m.f[0] > 0.5f; }
            }
            case Singularity.FX_DONE -> {
                if (m.n.length < 1) return;
                Task k = tasks.get(m.n[0]);
                if (k != null && k.done < 0) k.done = t;
            }
            default -> { }
        }
    }

    @Override
    public void tick(Minecraft mc) {
        int t = now();
        charges.values().removeIf(c -> t - c.start > 1300);
        orbs.values().removeIf(o -> t - o.start > 210);
        tasks.values().removeIf(k -> (k.done >= 0 && t - k.done > 30) || t - k.start > 400);
    }

    @Override
    public boolean active() { return !charges.isEmpty() || !orbs.isEmpty() || !tasks.isEmpty(); }

    @Override
    public void clear() {
        charges.clear();
        orbs.clear();
        tasks.clear();
    }

    private static Vec3 holdPoint(Entity e, float pt) {
        return e.getEyePosition(pt).add(e.getViewVector(pt).scale(2.15D)).add(0.0D, -0.16D, 0.0D);
    }

    /** How far out the rocks are (0 at home, 1 in the shell), how far round they've turned, and the swell before the snap. */
    private static float out(Task k, Rock r, float t) {
        float age = t - k.start - r.delay * 0.5f;
        float up = 1f - (float) Math.pow(1f - Fx.clamp01(age / 22f), 3);
        if (k.snap < 0) return up;
        float dur = k.early ? Singularity.EARLY_RETURN : Singularity.RESTORE - Singularity.SNAP;
        float u = Fx.clamp01((t - k.snap) / dur);
        // slams home: slow off the mark, fastest at the end
        return up * (1f - u * u * u);
    }

    private static float swell(Task k, float t) {
        float age = t - k.start;
        if (age < Singularity.HOLD_END) return 1f;
        float s = 1f + 0.04f * Fx.clamp01((age - Singularity.HOLD_END) / 6f);
        return s;
    }

    /** Where rock r is now (relative to the star), into out[]. */
    private static void rockAt(Task k, Rock r, float t, float[] out) {
        float o = out(k, r, t);
        float age = t - k.start;
        float a = r.orbitA + age * (0.006f + 0.01f * (1f - r.h)) * (r.h < 0.5f ? 1f : -1f);
        float sw = swell(k, t);
        float tx = Mth.cos(a) * r.orbitR * sw, ty = r.orbitY * sw + Mth.sin(age * 0.05f + r.h * 9f) * 0.4f, tz = Mth.sin(a) * r.orbitR * sw;
        // home, relative to the star
        float hx = (float) (r.hx - k.sx), hy = (float) (r.hy - k.sy), hz = (float) (r.hz - k.sz);
        // an arc on the way out and back
        float arc = Mth.sin(o * Mth.PI) * k.r * 0.25f;
        out[0] = Mth.lerp(o, hx, tx);
        out[1] = Mth.lerp(o, hy, ty) + arc;
        out[2] = Mth.lerp(o, hz, tz);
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
        VertexConsumer core = buf.getBuffer(FxRenderTypes.CORE);
        float t = now() + pt;
        for (Map.Entry<Integer, Charge> e : charges.entrySet()) {
            Entity who = mc.level.getEntity(e.getKey());
            if (who == null) continue;
            Charge ch = e.getValue();
            Vec3 hp = holdPoint(who, pt);
            float x = (float) (hp.x - c.x), y = (float) (hp.y - c.y), z = (float) (hp.z - c.z);
            float age = t - ch.start, k = Fx.clamp01(age / 45f);
            star(add, core, m, x, y, z, 0.12f + 0.28f * k, t, 0.6f + 0.4f * k);
            float lv = Fx.clamp01((t - ch.levelAt) / 10f);
            if (lv < 1f) Draw.flare(add, m, x, y, z, 1.6f * (1f - lv), 1f, 0.6f, 1f, 1f - lv);
        }
        for (Orb o : orbs.values()) {
            float age = t - o.start;
            float x = (float) (o.x + o.vx * age - c.x), y = (float) (o.y + o.vy * age - c.y), z = (float) (o.z + o.vz * age - c.z);
            star(add, core, m, x, y, z, 0.3f + 0.08f * o.stage, t, 1f);
            Draw.line(add, m, x, y, z, x - (float) o.vx * 2.5f, y - (float) o.vy * 2.5f, z - (float) o.vz * 2.5f, 0.35f, 0.85f, 0.3f, 1f, 0.5f);
        }
        float[] p = new float[3];
        for (Task k : tasks.values()) {
            float age = t - k.start;
            float x = (float) (k.sx - c.x), y = (float) (k.sy - c.y), z = (float) (k.sz - c.z);
            float gone = k.done >= 0 ? Fx.clamp01((t - k.done) / 8f) : 0f;
            float snapU = k.snap >= 0 ? Fx.clamp01((t - k.snap) / (k.early ? 4f : 19f)) : 0f;
            float alive = (1f - gone) * (1f - 0.7f * snapU);
            if (alive > 0.01f) {
                float size = (0.6f + 0.25f * k.stage) * (1f + 0.15f * Mth.sin(t * 0.3f)) * (1f - 0.5f * snapU);
                star(add, core, m, x, y, z, size, t, alive);
                // its pull: tilted rings turning about it
                for (int i = 0; i < 3; i++) {
                    float tilt = 0.35f + i * 0.5f, sp = t * (0.04f + i * 0.015f);
                    float nx = Mth.sin(tilt) * Mth.cos(sp), ny = Mth.cos(tilt), nz = Mth.sin(tilt) * Mth.sin(sp);
                    Draw.ring(add, m, x, y, z, nx, ny, nz, size * (3.2f + i * 1.3f), t * 0.06f * (i % 2 == 0 ? 1 : -1),
                            0.85f, 0.35f, 1f, 0.35f * alive);
                }
                // threads from the star to the rocks it holds, flickering
                int n = Math.min(k.rocks.size(), 28);
                for (int i = 0; i < n; i++) {
                    Rock r = k.rocks.get((i * 37) % k.rocks.size());
                    float fl = 0.5f + 0.5f * Mth.sin(t * 0.7f + i * 2.3f);
                    rockAt(k, r, t, p);
                    Draw.line(add, m, x, y, z, x + p[0], y + p[1], z + p[2], 0.06f, 0.9f, 0.5f, 1f, 0.35f * fl * alive * out(k, r, t));
                }
            }
            // the burst as it lands, the shock as it snaps, the slam as it all comes home
            float burst = Fx.clamp01(age / 14f);
            if (burst < 1f) {
                float gx = (float) (k.cx - c.x), gy = (float) (k.cy - c.y), gz = (float) (k.cz - c.z);
                Draw.ring(add, m, gx, gy + 0.6f, gz, 0f, 1f, 0f, k.r * 1.6f * Fx.easeOutCubic(burst), burst, 0.9f, 0.45f, 1f, 0.9f * (1f - burst));
                Draw.flare(add, m, x, y, z, 6f * (1f - burst), 1f, 0.7f, 1f, 1f - burst);
                Draw.gwBurst(Draw.gw(), m, gx, gy + 0.6f, gz, k.r * 1.4f, burst, 6203L, 0.75f, 0.45f, 1f, 0.9f);
            }
            if (k.done >= 0) {
                float u = Fx.clamp01((t - k.done) / 20f);
                float gx = (float) (k.cx - c.x), gy = (float) (k.cy - c.y), gz = (float) (k.cz - c.z);
                Draw.ring(add, m, gx, gy + 0.6f, gz, 0f, 1f, 0f, k.r * 2.2f * Fx.easeOutCubic(u), -u, 1f, 0.6f, 1f, 0.8f * (1f - u));
                Draw.flare(add, m, x, y, z, 8f * (1f - u), 1f, 0.8f, 1f, (1f - u) * (1f - u));
                Draw.glow(add, m, gx, gy + 1f, gz, k.r * 1.5f, 0.8f, 0.4f, 1f, 0.4f * (1f - u));
                Draw.gwBurst(Draw.gw(), m, gx, gy + 1f, gz, k.r * 2f, u, 6207L, 0.8f, 0.5f, 1f, 1f);
            }
        }
    }

    /** The star: a black core with a violet corona and a hot rim. */
    private static void star(VertexConsumer add, VertexConsumer core, Matrix4f m, float x, float y, float z, float r, float t, float k) {
        Draw.ball(core, m, x, y, z, r, 0f, 0f, 0f);
        Draw.glow(add, m, x, y, z, r * 6f, 0.75f, 0.25f, 1f, 0.55f * k);
        Draw.glow(add, m, x, y, z, r * 2.6f, 1f, 0.55f, 1f, 0.8f * k);
        Draw.ring(add, m, x, y, z, -Draw.lx, -Draw.ly, -Draw.lz, r * 1.6f, t * 0.2f, 1f, 0.85f, 1f, 0.9f * k);
        Draw.ring(add, m, x, y, z, -Draw.lx, -Draw.ly, -Draw.lz, r * 2.3f, -t * 0.13f, 0.8f, 0.35f, 1f, 0.5f * k);
    }

    // ------------------------------------------------------------------ rock

    @Override
    public boolean renderBlocks(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        if (tasks.isEmpty()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        Vec3 c = cam.getPosition();
        BlockRenderDispatcher br = mc.getBlockRenderer();
        float t = now() + pt;
        float[] p = new float[3];
        boolean any = false;
        for (Task k : tasks.values()) {
            if (k.done >= 0) continue;
            if ((k.sx - c.x) * (k.sx - c.x) + (k.sz - c.z) * (k.sz - c.z) > 200.0D * 200.0D) continue;
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(k.sx, k.sy, k.sz));
            for (Rock r : k.rocks) {
                rockAt(k, r, t, p);
                float o = out(k, r, t);
                float age = t - k.start;
                float sc = Mth.lerp(o, 1f, r.size);
                ps.pushPose();
                ps.translate(k.sx + p[0] - c.x, k.sy + p[1] - c.y, k.sz + p[2] - c.z);
                ps.mulPose(Axis.YP.rotationDegrees(age * r.spinY * o));
                ps.mulPose(Axis.XP.rotationDegrees(age * r.spinX * o));
                ps.scale(sc, sc, sc);
                ps.translate(-0.5D, -0.5D, -0.5D);
                br.renderSingleBlock(r.state, ps, buf, light, OverlayTexture.NO_OVERLAY);
                ps.popPose();
                any = true;
            }
        }
        return any;
    }
}
