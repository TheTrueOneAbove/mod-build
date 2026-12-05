package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trueoneabove.Packets;
import com.trueoneabove.ability.StoneCannon;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Stone Cannon on this client: the boulder packing itself together, its flight, and what it does when it lands. */
final class StoneCannonClient extends Part {
    private static final BlockState[] ROCK = {
            Blocks.STONE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState(),
            Blocks.ANDESITE.defaultBlockState(), Blocks.TUFF.defaultBlockState(), Blocks.COBBLED_DEEPSLATE.defaultBlockState(),
            Blocks.STONE.defaultBlockState(), Blocks.BASALT.defaultBlockState()};

    private static final class Charge {
        final int start;
        int stage = 1, levelAt = -100;

        Charge(int start) { this.start = start; }
    }

    private static final class Shot {
        final double x, y, z, vx, vy, vz;
        final int stage, start, owner;

        Shot(double x, double y, double z, double vx, double vy, double vz, int stage, int start, int owner) {
            this.x = x; this.y = y; this.z = z; this.vx = vx; this.vy = vy; this.vz = vz;
            this.stage = stage; this.start = start; this.owner = owner;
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
        final float x, y, z, nx, ny, nz;
        final int stage, start;

        Impact(float x, float y, float z, float nx, float ny, float nz, int stage, int start) {
            this.x = x; this.y = y; this.z = z; this.nx = nx; this.ny = ny; this.nz = nz; this.stage = stage; this.start = start;
        }
    }

    private final Map<Integer, Charge> charges = new HashMap<>();
    private final Map<Integer, Shot> shots = new HashMap<>();
    private final List<Bit> bits = new ArrayList<>();
    private final List<Impact> impacts = new ArrayList<>();

    private static int now() { return AbilityClient.tick; }

    @Override
    public void fx(Packets.AbilityFx m) {
        int t = now();
        switch (m.kind) {
            case StoneCannon.FX_CHARGE -> charges.put(m.entity, new Charge(t));
            case StoneCannon.FX_LEVEL -> {
                Charge c = charges.get(m.entity);
                if (c != null && m.f.length > 0) { c.stage = (int) m.f[0]; c.levelAt = t; }
            }
            case StoneCannon.FX_CANCEL -> charges.remove(m.entity);
            case StoneCannon.FX_FIRE -> {
                charges.remove(m.entity);
                if (m.f.length >= 4 && m.n.length >= 1) {
                AbilityClient.accent(new Vec3(m.x, m.y, m.z), 4f, 1f, 0.85f, 0.6f, 0, com.trueoneabove.Sfx.HIT_HEAVY_S.get(), 1.3f, 1.2f);
                    shots.put(m.n[0], new Shot(m.x, m.y, m.z, m.f[0], m.f[1], m.f[2], Mth.clamp((int) m.f[3], 1, 4), t, m.entity));
                }
            }
            case StoneCannon.FX_IMPACT -> {
                if (m.n.length >= 1) shots.remove(m.n[0]);
                if (m.f.length < 5 || m.f[4] < 0.5f) return;
                int stage = Mth.clamp((int) m.f[3], 1, 4);
                impacts.add(new Impact((float) m.x, (float) m.y, (float) m.z, m.f[0], m.f[1], m.f[2], stage, t));
                AbilityClient.punch(new Vec3(m.x, m.y, m.z), 0.25f + 0.3f * stage, 0f, 40f + 30f * stage, 0, 1f, 1f, 1f);
                // the ground it tore out, thrown back out of the hole
                var rnd = net.minecraft.util.RandomSource.create(t * 31L + m.n[0]);
                for (int i = 0; i < m.l.length && i + 1 < m.n.length && bits.size() < 400; i++) {
                    BlockPos bp = BlockPos.of(m.l[i]);
                    double ox = rnd.nextGaussian() * 0.5D, oy = rnd.nextGaussian() * 0.5D, oz = rnd.nextGaussian() * 0.5D;
                    double sp = 0.35D + rnd.nextDouble() * 0.5D * stage;
                    double vx = (m.f[0] + ox) * sp, vy = (m.f[1] + oy) * sp + 0.25D + rnd.nextDouble() * 0.35D, vz = (m.f[2] + oz) * sp;
                    bits.add(new Bit(Block.stateById(m.n[i + 1]), bp.getX() + 0.5D, bp.getY() + 0.5D, bp.getZ() + 0.5D,
                            vx, vy, vz, (float) rnd.nextGaussian() * 25f, 0.35f + rnd.nextFloat() * 0.45f, t, 30 + rnd.nextInt(25)));
                }
                // the boulder itself shatters
                for (int i = 0; i < 6 + stage * 4 && bits.size() < 400; i++) {
                    double sp = 0.3D + rnd.nextDouble() * 0.4D;
                    bits.add(new Bit(ROCK[rnd.nextInt(ROCK.length)], m.x, m.y, m.z,
                            (m.f[0] + rnd.nextGaussian() * 0.8D) * sp, (m.f[1] + rnd.nextGaussian() * 0.8D) * sp + 0.3D,
                            (m.f[2] + rnd.nextGaussian() * 0.8D) * sp, (float) rnd.nextGaussian() * 30f, 0.25f + rnd.nextFloat() * 0.3f, t, 20 + rnd.nextInt(20)));
                }
            }
            default -> { }
        }
    }

    @Override
    public void tick(Minecraft mc) {
        int t = now();
        charges.values().removeIf(c -> t - c.start > 1300);
        shots.values().removeIf(s -> t - s.start > 100);
        impacts.removeIf(i -> t - i.start > 40);
        Iterator<Bit> it = bits.iterator();
        while (it.hasNext()) {
            Bit b = it.next();
            if (t - b.start > b.life) { it.remove(); continue; }
            b.px = b.x; b.py = b.y; b.pz = b.z;
            b.vy -= 0.045D;
            b.vx *= 0.97D; b.vy *= 0.98D; b.vz *= 0.97D;
            b.x += b.vx; b.y += b.vy; b.z += b.vz;
        }
    }

    @Override
    public boolean active() { return !charges.isEmpty() || !shots.isEmpty() || !bits.isEmpty() || !impacts.isEmpty(); }

    @Override
    public void clear() {
        charges.clear();
        shots.clear();
        bits.clear();
        impacts.clear();
    }

    private static Vec3 holdPoint(Entity e, float pt) {
        return e.getEyePosition(pt).add(e.getViewVector(pt).scale(2.0D)).add(0.0D, -0.22D, 0.0D);
    }

    /** How big the forming boulder is after age ticks (it grows all the way to full charge at 80). */
    private static float chargeSize(float age) {
        float k = Mth.clamp(age / 80f, 0f, 1f);
        return (float) (StoneCannon.SIZE[0] * 0.5D + (StoneCannon.SIZE[3] - StoneCannon.SIZE[0] * 0.5D) * Math.pow(k, 0.8D));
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
            Vec3 hp = holdPoint(who, pt);
            float x = (float) (hp.x - c.x), y = (float) (hp.y - c.y), z = (float) (hp.z - c.z);
            float age = t - ch.start, size = chargeSize(age);
            // pressure gathering: a dust-coloured halo, a ring that tightens with each stage
            Draw.glow(add, m, x, y, z, size * 3.2f, 0.8f, 0.7f, 0.55f, 0.18f + 0.05f * ch.stage);
            float lv = Fx.clamp01((t - ch.levelAt) / 10f);
            if (lv < 1f) {
                Vec3 look = who.getViewVector(pt);
                Draw.ring(add, m, x, y, z, (float) look.x, (float) look.y, (float) look.z, size * (1.2f + 2.5f * Fx.easeOutCubic(lv)), lv * 2f,
                        1f, 0.9f, 0.7f, 0.85f * (1f - lv));
                Draw.flare(add, m, x, y, z, size * 2.2f * (1f - lv), 1f, 0.95f, 0.85f, 0.8f * (1f - lv));
            }
            if (ch.stage >= 3) {
                for (int i = 0; i < 3; i++) {
                    float a = t * 0.9f + i * 2.1f, b = t * 1.3f + i;
                    Draw.flare(add, m, x + Mth.cos(a) * size * 1.1f, y + Mth.sin(b) * size, z + Mth.sin(a) * size * 1.1f, 0.25f,
                            0.75f, 0.85f, 1f, 0.6f * (0.5f + 0.5f * Mth.sin(t * 2.3f + i)));
                }
            }
        }
        for (Shot s : shots.values()) {
            float age = t - s.start;
            double px = s.x + s.vx * age, py = s.y + s.vy * age, pz = s.z + s.vz * age;
            float x = (float) (px - c.x), y = (float) (py - c.y), z = (float) (pz - c.z);
            float size = (float) StoneCannon.SIZE[s.stage - 1];
            double sp = Math.sqrt(s.vx * s.vx + s.vy * s.vy + s.vz * s.vz);
            float nx = (float) (s.vx / sp), ny = (float) (s.vy / sp), nz = (float) (s.vz / sp);
            // the air it shoves: cones of pressure peeling off behind it, brightest at the muzzle
            for (int k = 0; k < 5; k++) {
                float back = k * 1.4f + (age * 1.7f % 1.4f);
                float fade = (1f - k / 5f) * (0.25f + 0.75f * (float) Math.exp(-age / 6f));
                Draw.ring(add, m, x - nx * back * (float) sp * 0.5f, y - ny * back * (float) sp * 0.5f, z - nz * back * (float) sp * 0.5f,
                        nx, ny, nz, size * (1.4f + k * 0.5f), age * 0.3f + k, 0.95f, 0.9f, 0.8f, 0.35f * fade);
            }
            Draw.line(add, m, x, y, z, x - nx * (float) sp * 3f, y - ny * (float) sp * 3f, z - nz * (float) sp * 3f, size * 1.4f,
                    0.85f, 0.78f, 0.65f, 0.25f);
            Draw.glow(add, m, x, y, z, size * 2.5f, 0.9f, 0.8f, 0.6f, 0.2f);
        }
        for (Impact i : impacts) {
            float u = Fx.clamp01((t - i.start) / 16f);
            float x = i.x - (float) c.x, y = i.y - (float) c.y, z = i.z - (float) c.z;
            float f = 1f - u;
            float reach = 2.5f + i.stage * 2.2f;
            Draw.flare(add, m, x, y, z, (1.5f + i.stage) * f * f + 0.2f, 1f, 0.95f, 0.85f, f * f);
            Draw.streaks(add, m, x, y, z, 8 + 3 * i.stage, reach * 1.4f, u, 0.35f + 0.1f * i.stage, false, 53L + (long) (i.x * 7f), 1f, 0.9f, 0.7f, 0.9f);
            Draw.glow(add, m, x, y, z, reach * 1.2f, 1f, 0.8f, 0.55f, 0.5f * f * f);
            Draw.gwBurst(Draw.gw(), m, x, y, z, reach * 1.3f, u, 6101L + (long) (i.x * 7f), 1f, 0.85f, 0.6f, 0.9f);
            Draw.ring(add, m, x, y, z, i.nx, i.ny, i.nz, 0.6f + reach * Fx.easeOutCubic(u), u, 1f, 0.92f, 0.75f, 0.9f * f);
            Draw.ring(add, m, x, y, z, i.nx, i.ny, i.nz, 0.4f + reach * 1.8f * Fx.easeOutCubic(Fx.clamp01((t - i.start) / 26f)), -u,
                    0.85f, 0.8f, 0.7f, 0.45f * (1f - Fx.clamp01((t - i.start) / 26f)));
        }
    }

    // ------------------------------------------------------------------ rock

    /** A rough ball of stone blocks around (cx, cy, cz) (relative to the camera), radius size, turned by spin. */
    private static void boulder(PoseStack ps, MultiBufferSource buf, BlockRenderDispatcher br, int light, float cx, float cy, float cz,
                                float size, int count, long seed, float spinX, float spinY) {
        float golden = 2.39996323f;
        for (int i = 0; i < count; i++) {
            float k = (i + 0.5f) / count;
            float yy = 1f - 2f * k, rr = Mth.sqrt(Math.max(0f, 1f - yy * yy)), th = golden * i;
            float h = Draw.hash(seed * 977L + i);
            float rad = size * (0.35f + 0.35f * h);
            float ox = Mth.cos(th) * rr * rad, oy = yy * rad, oz = Mth.sin(th) * rr * rad;
            float bs = size * (0.7f + 0.35f * Draw.hash(seed * 31L + i * 7L));
            ps.pushPose();
            ps.translate(cx, cy, cz);
            ps.mulPose(Axis.YP.rotationDegrees(spinY));
            ps.mulPose(Axis.XP.rotationDegrees(spinX));
            ps.translate(ox, oy, oz);
            ps.mulPose(Axis.YP.rotationDegrees(h * 360f));
            ps.mulPose(Axis.ZP.rotationDegrees(Draw.hash(seed + i * 13L) * 90f));
            ps.scale(bs, bs, bs);
            ps.translate(-0.5D, -0.5D, -0.5D);
            br.renderSingleBlock(ROCK[(int) (Draw.hash(seed * 7L + i) * ROCK.length) % ROCK.length], ps, buf, light, OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }
    }

    @Override
    public boolean renderBlocks(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        Vec3 c = cam.getPosition();
        BlockRenderDispatcher br = mc.getBlockRenderer();
        float t = now() + pt;
        boolean any = false;
        for (Map.Entry<Integer, Charge> e : charges.entrySet()) {
            Entity who = mc.level.getEntity(e.getKey());
            if (who == null) continue;
            Charge ch = e.getValue();
            Vec3 hp = holdPoint(who, pt);
            float age = t - ch.start, size = chargeSize(age);
            int count = 4 + (int) (Mth.clamp(age / 80f, 0f, 1f) * 14f);
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(hp));
            float shake = ch.stage >= 3 ? 0.03f * ch.stage : 0f;
            boulder(ps, buf, br, light, (float) (hp.x - c.x) + (Draw.hash((long) t) - 0.5f) * shake,
                    (float) (hp.y - c.y) + (Draw.hash((long) t + 99L) - 0.5f) * shake, (float) (hp.z - c.z),
                    size, count, e.getKey(), age * 3f, age * 5f);
            // fragments flying in from the ground round the caster
            Vec3 feet = who.getPosition(pt);
            int lightF = LevelRenderer.getLightColor(mc.level, who.blockPosition());
            for (int i = (int) age - 10; i <= (int) age; i++) {
                if (i < 0) continue;
                for (int j = 0; j < 2; j++) {
                    long seed = e.getKey() * 7919L + i * 31L + j;
                    float u = (t - ch.start - i) / 10f;
                    if (u < 0f || u > 1f) continue;
                    float a = Draw.hash(seed) * Mth.TWO_PI, r = 3.5f + 5f * Draw.hash(seed + 1L);
                    double sx = feet.x + Mth.cos(a) * r, sy = feet.y + 0.2D, sz = feet.z + Mth.sin(a) * r;
                    float e2 = u * u;
                    double x = Mth.lerp(e2, sx, hp.x), y = Mth.lerp(e2, sy, hp.y) + Math.sin(u * Math.PI) * 1.6D, z = Mth.lerp(e2, sz, hp.z);
                    float bs = 0.22f * (1f - u * 0.5f);
                    ps.pushPose();
                    ps.translate(x - c.x, y - c.y, z - c.z);
                    ps.mulPose(Axis.YP.rotationDegrees(u * 400f + a * 50f));
                    ps.mulPose(Axis.XP.rotationDegrees(u * 300f));
                    ps.scale(bs, bs, bs);
                    ps.translate(-0.5D, -0.5D, -0.5D);
                    br.renderSingleBlock(ROCK[(int) (Draw.hash(seed + 5L) * ROCK.length) % ROCK.length], ps, buf, lightF, OverlayTexture.NO_OVERLAY);
                    ps.popPose();
                }
            }
            any = true;
        }
        for (Shot s : shots.values()) {
            float age = t - s.start;
            double px = s.x + s.vx * age, py = s.y + s.vy * age, pz = s.z + s.vz * age;
            if ((px - c.x) * (px - c.x) + (py - c.y) * (py - c.y) + (pz - c.z) * (pz - c.z) > 256.0D * 256.0D) continue;
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(px, py, pz));
            boulder(ps, buf, br, light, (float) (px - c.x), (float) (py - c.y), (float) (pz - c.z),
                    (float) StoneCannon.SIZE[s.stage - 1], 6 + s.stage * 3, s.owner, age * 40f, age * 25f);
            any = true;
        }
        for (Bit b : bits) {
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
            br.renderSingleBlock(b.state, ps, buf, LevelRenderer.getLightColor(mc.level, BlockPos.containing(x, y, z)), OverlayTexture.NO_OVERLAY);
            ps.popPose();
            any = true;
        }
        return any;
    }
}
