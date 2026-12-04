package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trueoneabove.Packets;
import com.trueoneabove.Platform;
import com.trueoneabove.ability.Supernova;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Supernova on this client: the rift opening while Alt is held, the black star with its burning disk of torn-up
 * ground, the silence, the flash, the blast and the ring it leaves hanging in the sky.
 */
final class SupernovaClient extends Part {
    private static final int DRAW_CAP = Platform.ANDROID ? 500 : 1200;
    private static final int FLING = Platform.ANDROID ? 300 : 650;

    private static final class Charge {
        final int start;
        final float x, y, z;

        Charge(int start, float x, float y, float z) { this.start = start; this.x = x; this.y = y; this.z = z; }
    }

    private static final class Piece {
        final BlockState state;
        final float sx, sy, sz, t0, h1, h2, h3, h4, rd, th;

        Piece(BlockState state, float sx, float sy, float sz, float t0, float h1, float h2, float h3, float h4, float rd, float th) {
            this.state = state; this.sx = sx; this.sy = sy; this.sz = sz; this.t0 = t0;
            this.h1 = h1; this.h2 = h2; this.h3 = h3; this.h4 = h4; this.rd = rd; this.th = th;
        }
    }

    private static final class Cast {
        final int id, start;
        final float x, y, z, peelR, groundY;
        final List<Piece> pieces = new ArrayList<>();
        boolean boomed;

        Cast(int id, int start, float x, float y, float z, float peelR, float groundY) {
            this.id = id; this.start = start; this.x = x; this.y = y; this.z = z; this.peelR = peelR; this.groundY = groundY;
        }
    }

    private static final class Fling {
        final BlockState state;
        final float sx, sy, sz, ex, ey, ez, spin, size;
        final int start;

        Fling(BlockState state, float sx, float sy, float sz, float ex, float ey, float ez, float spin, float size, int start) {
            this.state = state; this.sx = sx; this.sy = sy; this.sz = sz; this.ex = ex; this.ey = ey; this.ez = ez;
            this.spin = spin; this.size = size; this.start = start;
        }
    }

    /** A blast seen without its star (the cast was out of range). */
    private static final class Boom {
        final int start;
        final float x, y, z, r;

        Boom(int start, float x, float y, float z, float r) { this.start = start; this.x = x; this.y = y; this.z = z; this.r = r; }
    }

    private final Map<Integer, Charge> charges = new HashMap<>();
    private final Map<Integer, Cast> casts = new HashMap<>();
    private final List<Fling> flings = new ArrayList<>();
    private final List<Boom> booms = new ArrayList<>();

    private static int now() { return AbilityClient.tick; }

    private static float phase(float t, float a, float b) { return Supernova.phase(t, a, b); }

    @Override
    public void fx(Packets.AbilityFx m) {
        int t = now();
        switch (m.kind) {
            case Supernova.FX_CHARGE -> charges.put(m.entity, new Charge(t, (float) m.x, (float) m.y, (float) m.z));
            case Supernova.FX_CANCEL -> charges.remove(m.entity);
            case Supernova.FX_CAST -> {
                charges.remove(m.entity);
                if (m.n.length >= 1 && m.f.length >= 2) casts.put(m.n[0], new Cast(m.n[0], t, (float) m.x, (float) m.y, (float) m.z, m.f[0], m.f[1]));
                AbilityClient.rumble(new Vec3(m.x, m.y, m.z), 0.55f, 160f, 0, Supernova.IMPACT);
            }
            case Supernova.FX_PEEL -> {
                if (m.n.length < 1) return;
                Cast c = casts.get(m.n[0]);
                if (c == null) return;
                float age = t - c.start;
                for (int i = 0; i < m.l.length && i + 1 < m.n.length; i++) {
                    BlockPos bp = BlockPos.of(m.l[i]);
                    long seed = m.l[i] * 31L + c.id;
                    float h1 = Draw.hash(seed), h2 = Draw.hash(seed + 1L), h3 = Draw.hash(seed + 2L), h4 = Draw.hash(seed + 3L);
                    float dx = bp.getX() + 0.5f - c.x, dz = bp.getZ() + 0.5f - c.z;
                    // each piece joins the disk near where it came from, a little further in
                    float rd = Mth.clamp(Mth.sqrt(dx * dx + dz * dz) * (0.55f + 0.3f * h1), 4f, c.peelR * 0.75f);
                    c.pieces.add(new Piece(Block.stateById(m.n[i + 1]), bp.getX() + 0.5f, bp.getY() + 0.5f, bp.getZ() + 0.5f,
                            age, h1, h2, h3, h4, rd, (float) Mth.atan2(dz, dx)));
                }
            }
            case Supernova.FX_BOOM -> {
                AbilityClient.punch(new Vec3(m.x, m.y, m.z), 2.6f, 1f, 300f, 0, 0.9f, 0.8f, 1f);
                AbilityClient.rumble(new Vec3(m.x, m.y, m.z), 1.2f, 320f, 0, 160);
                Cast c = m.n.length >= 1 ? casts.get(m.n[0]) : null;
                if (c == null) {
                    booms.add(new Boom(t, (float) m.x, (float) m.y, (float) m.z, m.f.length > 0 ? m.f[0] : 96f));
                    return;
                }
                c.boomed = true;
                // what the star swallowed is thrown back out across the land
                int step = Math.max(1, c.pieces.size() / FLING);
                for (int i = 0; i < c.pieces.size(); i += step) {
                    Piece p = c.pieces.get(i);
                    float a = p.h1 * Mth.TWO_PI * 7f, dist = (95f + 45f * p.h2) * (Supernova.PEEL_R > 40 ? 1f : 0.7f);
                    flings.add(new Fling(p.state, c.x + (p.h3 - 0.5f), c.y + (p.h4 - 0.5f), c.z + (p.h2 - 0.5f),
                            c.x + Mth.cos(a) * dist, c.groundY + 2f + 16f * p.h3, c.z + Mth.sin(a) * dist,
                            (p.h4 - 0.5f) * 40f, 0.9f, t));
                }
            }
            default -> { }
        }
    }

    @Override
    public void tick(Minecraft mc) {
        int t = now();
        charges.values().removeIf(c -> t - c.start > 1300);
        casts.values().removeIf(c -> t - c.start > Supernova.END + 10);
        flings.removeIf(f -> t - f.start > 48);
        booms.removeIf(b -> t - b.start > 190);
    }

    @Override
    public boolean active() { return !charges.isEmpty() || !casts.isEmpty() || !flings.isEmpty() || !booms.isEmpty(); }

    @Override
    public void clear() {
        charges.clear();
        casts.clear();
        flings.clear();
        booms.clear();
    }

    // ------------------------------------------------------------------ the timeline (God Wand's SupernovaSequence)

    private static float coreRadius(float a) {
        float k = Mth.clamp(a / 340f, 0f, 0.9647059f);
        return (0.15f + (float) Math.pow(k, 0.95D) * 8.35f) * (1f - phase(a, 328f, 330f));
    }

    private static float ribbons(float a) { return phase(a, 0f, 25f) * (1f - phase(a, 322f, 328f)); }

    private static float pressure(float a) { return phase(a, 12f, 220f) * (0.35f + 0.65f * phase(a, 175f, 320f)); }

    private static float skyCollapse(float a) { return phase(a, 442f, 534f); }

    private static float skyScale(float a) { return (1f + 0.65f * phase(a, 348f, 368f)) * (1f - skyCollapse(a)); }

    /** Where a piece of torn-up ground is at age a (into out, relative to nothing: world coordinates). */
    private static void place(Cast c, Piece p, float a, float[] out) {
        float u = Fx.smoother((a - p.t0) / 30f);
        float sw = phase(a, 250f + p.h1 * 14f, Supernova.SWALLOW_END);
        float tight = 1f - 0.45f * phase(a, 150f, Supernova.SWALLOW_END);
        float rd = p.rd * tight * (1f - sw);
        float spinUp = 1f + 2.2f * phase(a, 150f, Supernova.SWALLOW_END);
        float th = p.th + a * (0.02f + 0.35f / Mth.sqrt(Math.max(p.rd, 2f))) * spinUp;
        float dx = Mth.cos(th) * rd, dz = Mth.sin(th) * rd;
        // a disk tipped a little, thickest at its middle radius
        float dy = Mth.sin(th) * rd * 0.18f + (p.h2 - 0.5f) * 2.5f * (rd / Math.max(1f, c.peelR)) * 4f;
        float ex = c.x + dx, ey = c.y + dy, ez = c.z + dz;
        float lift = Mth.sin(u * Mth.PI) * (3f + 6f * p.h3);
        out[0] = Mth.lerp(u, p.sx, ex);
        out[1] = Mth.lerp(u, p.sy, ey) + lift;
        out[2] = Mth.lerp(u, p.sz, ez);
        out[3] = Mth.lerp(u, 1f, 0.5f + 0.35f * p.h4) * (1f - sw);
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
        for (Charge ch : charges.values()) {
            float age = t - ch.start, k = phase(age, 0f, Supernova.CHARGE);
            float x = ch.x - (float) cp.x, y = ch.y - (float) cp.y, z = ch.z - (float) cp.z;
            // the rift: a black point that widens, violet light bleeding round it, rings winding tighter
            float r = 0.25f + 1.9f * k;
            Draw.ball(core, m, x, y, z, r, 0f, 0f, 0f);
            Draw.glow(add, m, x, y, z, r * 4f + 2f, 0.55f, 0.15f, 1f, 0.35f + 0.3f * k);
            Draw.glow(add, m, x, y, z, r * 9f + 4f, 0.35f, 0.05f, 0.8f, 0.15f + 0.15f * k);
            for (int i = 0; i < 3; i++) {
                float tilt = i * 1.05f + age * 0.01f;
                Draw.ring(add, m, x, y, z, Mth.sin(tilt) * 0.4f, 1f, Mth.cos(tilt) * 0.4f, r * (2.2f + i * 0.9f), age * (0.05f + i * 0.02f),
                        0.7f, 0.3f, 1f, 0.5f * k + 0.1f);
            }
            // light drawn in from all round
            for (int i = 0; i < 10; i++) {
                float s = ((age * 0.03f + i * 0.1f) % 1f), a = i * 2.39996f + age * 0.02f, b = Mth.sin(i * 1.7f) * 0.8f;
                float d = (1f - s) * (6f + 10f * k);
                float px = x + Mth.cos(a) * Mth.cos(b) * d, py = y + Mth.sin(b) * d, pz = z + Mth.sin(a) * Mth.cos(b) * d;
                Draw.line(add, m, px, py, pz, x, y, z, 0.25f * s, 0.75f, 0.45f, 1f, 0.6f * s * k);
            }
            if (age >= Supernova.CHARGE) Draw.flare(add, m, x, y, z, r * 3f * (0.8f + 0.2f * Mth.sin(age * 0.6f)), 0.9f, 0.7f, 1f, 0.6f);
        }
        for (Cast c : casts.values()) drawStar(add, core, m, cp, c, t - c.start);
        for (Boom b : booms) drawBlast(add, core, m, cp, b.x, b.y, b.z, b.r, t - b.start + Supernova.DETONATION);
    }

    private static void drawStar(VertexConsumer add, VertexConsumer core, Matrix4f m, Vec3 cp, Cast c, float a) {
        float x = c.x - (float) cp.x, y = c.y - (float) cp.y, z = c.z - (float) cp.z;
        if (a < Supernova.DETONATION) {
            float r = coreRadius(a), pr = pressure(a), rib = ribbons(a);
            if (r > 0.02f) Draw.ball(core, m, x, y, z, r, 0f, 0f, 0f);
            // the photon ring and the burning disk, hot white at the edge of the dark going to orange then violet
            Draw.glow(add, m, x, y, z, r * 2.6f + 1f, 1f, 0.85f, 0.6f, 0.45f * (0.4f + 0.6f * pr));
            Draw.glow(add, m, x, y, z, r * 6f + 6f, 1f, 0.45f, 0.15f, 0.25f * pr);
            Draw.glow(add, m, x, y, z, r * 14f + 20f, 0.5f, 0.15f, 0.9f, 0.12f * pr);
            float spin = a * 0.04f * (1f + 2f * pr);
            for (int i = 0; i < 6; i++) {
                float k = i / 5f;
                float rr = r * (1.25f + k * 2.8f) + k * 6f;
                float cr = 1f, cg = Mth.lerp(k, 0.9f, 0.3f), cb = Mth.lerp(k, 0.75f, 0.85f);
                Draw.ring(add, m, x, y, z, 0f, 0.98f, 0.18f, rr, spin * (1.4f - k), cr, cg, cb, (0.75f - 0.5f * k) * (0.3f + 0.7f * pr) * (r > 0.05f ? 1f : 0f));
            }
            // the ring of light bent over the top of the dark
            Draw.ring(add, m, x, y, z, Draw.lx, Draw.ly, Draw.lz, r * 1.18f, -spin, 1f, 0.95f, 0.85f, 0.8f * Math.min(1f, r));
            // ribbons of light spiralling in
            if (rib > 0f) {
                int n = Platform.ANDROID ? 10 : 18;
                for (int i = 0; i < n; i++) {
                    float s = ((a * 0.02f + i * (1f / n)) % 1f);
                    float d0 = (1f - s) * c.peelR * 0.9f + r, d1 = Math.max(r, d0 - 4f - 6f * pr);
                    float a0 = i * 2.39996f + a * 0.03f + s * 4f, a1 = a0 + 0.5f + pr;
                    Draw.line(add, m, x + Mth.cos(a0) * d0, y + Mth.sin(a0) * d0 * 0.18f, z + Mth.sin(a0) * d0,
                            x + Mth.cos(a1) * d1, y + Mth.sin(a1) * d1 * 0.18f, z + Mth.sin(a1) * d1, 0.5f + r * 0.15f,
                            1f, 0.55f, 0.3f, 0.5f * rib * s);
                }
            }
            // a pulse rolling out at the start
            float pulse = phase(a, 0f, 2f) * (1f - phase(a, 5f, 22f));
            if (pulse > 0f) Draw.ring(add, m, x, y, z, 0f, 1f, 0f, 6f + 90f * phase(a, 0f, 22f), 0f, 0.8f, 0.5f, 1f, 0.65f * pulse);
            // the silence, then the flash
            float fl = phase(a, 332f, 344f);
            if (fl > 0f) {
                Draw.flare(add, m, x, y, z, 2f + 40f * fl, 1f, 0.97f, 0.9f, fl);
                Draw.glow(add, m, x, y, z, 10f + 120f * fl, 1f, 0.9f, 0.8f, 0.6f * fl);
            }
            return;
        }
        drawBlast(add, core, m, cp, c.x, c.y, c.z, (float) Supernova.BLAST, a);
    }

    /** The detonation and what follows it, at age a of the whole sequence (348 = the blast). */
    private static void drawBlast(VertexConsumer add, VertexConsumer core, Matrix4f m, Vec3 cp, float cx, float cy, float cz, float blast, float a) {
        float x = cx - (float) cp.x, y = cy - (float) cp.y, z = cz - (float) cp.z;
        float b = a - Supernova.DETONATION;
        float u = Fx.easeOutExpo(b / 40f), f = 1f - Fx.clamp01(b / 60f);
        // the blast front, rolling out in every direction
        Draw.flare(add, m, x, y, z, 30f + 80f * u, 1f, 0.95f, 0.85f, f * f);
        Draw.glow(add, m, x, y, z, blast * 1.6f * (0.3f + 0.7f * u), 1f, 0.6f, 0.3f, 0.7f * f);
        Draw.glow(add, m, x, y, z, blast * 2.6f * u, 0.6f, 0.2f, 1f, 0.35f * f);
        Draw.streaks(add, m, x, y, z, 56, blast * 1.5f, Fx.clamp01(b / 50f), 3.5f, false, 9157L, 1f, 0.85f, 0.65f, 0.9f);
        Draw.streaks(add, m, x, y, z, 28, blast * 1.1f, Fx.clamp01(b / 36f), 2.2f, false, 4411L, 0.7f, 0.5f, 1f, 0.8f);
        Draw.gwBurst(Draw.gw(), m, x, y, z, blast * 0.8f, Fx.clamp01(b / 60f), 6203L, 1f, 0.8f, 0.55f, 1f);
        Draw.ring(add, m, x, y, z, 0f, 1f, 0f, blast * 1.3f * u, b * 0.02f, 1f, 0.8f, 0.6f, 0.9f * f);
        Draw.ring(add, m, x, y, z, 1f, 0f, 0f, blast * u, -b * 0.02f, 1f, 0.6f, 0.4f, 0.6f * f);
        Draw.ring(add, m, x, y, z, 0f, 0f, 1f, blast * u, b * 0.015f, 1f, 0.6f, 0.4f, 0.6f * f);
        float u2 = Fx.easeOutCubic(b / 70f);
        Draw.ring(add, m, x, y - 18f, z, 0f, 1f, 0f, blast * 2.2f * u2, 0f, 0.9f, 0.55f, 0.4f, 0.55f * (1f - Fx.clamp01(b / 70f)));
        // the remnant: a dark heart in a vast ring of light hanging in the sky, until it folds shut
        float sky = skyScale(a), dark = phase(a, 348f, 368f) * (1f - skyCollapse(a));
        if (sky > 0.01f) {
            float hy = y + 30f, rr = 70f * sky;
            if (dark > 0.02f) Draw.ball(core, m, x, hy, z, 3f + 5f * dark, 0f, 0f, 0f);
            Draw.glow(add, m, x, hy, z, 16f * sky, 1f, 0.8f, 0.6f, 0.5f * dark);
            for (int i = 0; i < 4; i++) {
                float k = i / 3f;
                Draw.ring(add, m, x, hy, z, 0.15f, 0.97f, 0.2f, rr * (0.35f + 0.65f * k), a * 0.01f * (1.5f - k),
                        1f, Mth.lerp(k, 0.8f, 0.35f), Mth.lerp(k, 0.6f, 1f), 0.45f * sky * (1f - 0.4f * k));
            }
        }
        float closing = a >= 442f ? 0.65f * phase(a, 442f, 448f) * (1f - phase(a, 528f, 534f)) : 0f;
        if (closing > 0f) Draw.ring(add, m, x, y + 30f, z, 0f, 1f, 0f, 225f * (1f - skyCollapse(a)) + 2f, 0f, 0.8f, 0.5f, 1f, closing);
    }

    // ------------------------------------------------------------------ rock

    @Override
    public boolean renderBlocks(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        Vec3 cp = cam.getPosition();
        BlockRenderDispatcher br = mc.getBlockRenderer();
        float t = now() + pt;
        boolean any = false;
        int drawn = 0;
        float[] o = new float[4];
        BlockPos.MutableBlockPos lp = new BlockPos.MutableBlockPos();
        for (Cast c : casts.values()) {
            float a = t - c.start;
            if (c.boomed || a > Supernova.SWALLOW_END + 2 || c.pieces.isEmpty()) continue;
            if ((c.x - cp.x) * (c.x - cp.x) + (c.z - cp.z) * (c.z - cp.z) > 320.0D * 320.0D) continue;
            int skyLight = LevelRenderer.getLightColor(mc.level, lp.set(c.x, c.y, c.z));
            int step = Math.max(1, (c.pieces.size() + DRAW_CAP - 1) / DRAW_CAP);
            for (int i = 0; i < c.pieces.size() && drawn < DRAW_CAP; i += step) {
                Piece p = c.pieces.get(i);
                place(c, p, a, o);
                float s = o[3];
                if (s <= 0.02f) continue;
                int light = o[1] > c.groundY + 6f ? skyLight : LevelRenderer.getLightColor(mc.level, lp.set(o[0], o[1], o[2]));
                ps.pushPose();
                ps.translate(o[0] - cp.x, o[1] - cp.y, o[2] - cp.z);
                ps.mulPose(Axis.YP.rotationDegrees(p.h1 * 360f + (a - p.t0) * (p.h2 - 0.5f) * 14f));
                ps.mulPose(Axis.XP.rotationDegrees(p.h3 * 360f + (a - p.t0) * (p.h4 - 0.5f) * 10f));
                ps.scale(s, s, s);
                ps.translate(-0.5D, -0.5D, -0.5D);
                br.renderSingleBlock(p.state, ps, buf, light, OverlayTexture.NO_OVERLAY);
                ps.popPose();
                drawn++;
            }
            any = true;
        }
        for (Fling f : flings) {
            if (drawn >= DRAW_CAP) break;
            float age = t - f.start, u = Fx.easeOutCubic(age / 44f);
            float s = f.size * (1f - Fx.smooth((age - 40f) / 8f));
            if (s <= 0.02f) continue;
            float x = Mth.lerp(u, f.sx, f.ex), y = Mth.lerp(u, f.sy, f.ey) + Mth.sin(u * Mth.PI) * 12f, z = Mth.lerp(u, f.sz, f.ez);
            ps.pushPose();
            ps.translate(x - cp.x, y - cp.y, z - cp.z);
            ps.mulPose(Axis.XP.rotationDegrees(age * f.spin));
            ps.mulPose(Axis.ZP.rotationDegrees(age * f.spin * 0.7f));
            ps.scale(s, s, s);
            ps.translate(-0.5D, -0.5D, -0.5D);
            br.renderSingleBlock(f.state, ps, buf, LevelRenderer.getLightColor(mc.level, lp.set(x, y, z)), OverlayTexture.NO_OVERLAY);
            ps.popPose();
            drawn++;
            any = true;
        }
        return any;
    }
}
