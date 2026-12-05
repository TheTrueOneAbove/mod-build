package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trueoneabove.Packets;
import com.trueoneabove.ability.BlockDominion;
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

/** Block Dominion on this client: the torn-up ground circling its caster, the volley, and where it strikes. */
final class BlockDominionClient extends Part {
    private static final class Orb {
        final BlockState state;
        final float fx, fy, fz;
        final int at;

        Orb(BlockState state, float fx, float fy, float fz, int at) { this.state = state; this.fx = fx; this.fy = fy; this.fz = fz; this.at = at; }
    }

    private static final class Ring {
        final int start;
        final Map<Integer, Orb> orbs = new HashMap<>();

        Ring(int start) { this.start = start; }
    }

    private static final class Shot {
        final int entity, slot, start;
        final BlockState state;
        final Vec3 from, dir;

        Shot(int entity, int slot, BlockState state, Vec3 from, Vec3 dir, int start) {
            this.entity = entity; this.slot = slot; this.state = state; this.from = from; this.dir = dir; this.start = start;
        }

        Vec3 at(float t) { return from.add(dir.scale(Math.min(BlockDominion.RANGE, BlockDominion.SPEED * Math.max(0f, t - start)))); }
    }

    /** A falling block (the caster left) or a strike's flash (state null). */
    private static final class Bit {
        final BlockState state;
        final float x, y, z;
        final int at;

        Bit(BlockState state, float x, float y, float z, int at) { this.state = state; this.x = x; this.y = y; this.z = z; this.at = at; }
    }

    private final Map<Integer, Ring> rings = new HashMap<>();
    private final List<Shot> shots = new ArrayList<>();
    private final List<Bit> bits = new ArrayList<>();

    private static int now() { return AbilityClient.tick; }

    @Override
    public void fx(Packets.AbilityFx m) {
        int t = now();
        switch (m.kind) {
            case BlockDominion.FX_GRAB -> {
                int age = m.f.length > 0 ? (int) m.f[0] : 0;
                Ring r = rings.computeIfAbsent(m.entity, k -> new Ring(t - age));
                for (int i = 0; i < m.l.length && i * 2 + 1 < m.n.length; i++) {
                    BlockPos bp = BlockPos.of(m.l[i]);
                    r.orbs.put(m.n[i * 2], new Orb(Block.stateById(m.n[i * 2 + 1]), bp.getX() + 0.5f, bp.getY() + 0.5f, bp.getZ() + 0.5f, t));
                }
            }
            case BlockDominion.FX_FIRE -> {
                if (m.n.length < 2 || m.f.length < 3) break;
                Ring r = rings.get(m.entity);
                if (r != null) {
                    r.orbs.remove(m.n[0]);
                    if (r.orbs.isEmpty()) rings.remove(m.entity);
                }
                shots.add(new Shot(m.entity, m.n[0], Block.stateById(m.n[1]), new Vec3(m.x, m.y, m.z), new Vec3(m.f[0], m.f[1], m.f[2]), t));
                AbilityClient.accent(new Vec3(m.x, m.y, m.z), 2f, 0.9f, 0.8f, 0.7f, 0, com.trueoneabove.Sfx.HIT_HEAVY_S.get(), 0.4f, 1.5f);
            }
            case BlockDominion.FX_HIT -> {
                if (m.n.length > 0) shots.removeIf(s -> s.entity == m.entity && s.slot == m.n[0]);
                bits.add(new Bit(null, (float) m.x, (float) m.y, (float) m.z, t));
                AbilityClient.punch(new Vec3(m.x, m.y, m.z), 0.12f, 0f, 36f, 0, 1f, 1f, 1f);
                AbilityClient.accent(new Vec3(m.x, m.y, m.z), 3f, 1f, 0.85f, 0.65f, 0, com.trueoneabove.Sfx.HIT_HEAVY_S.get(), 0.6f, 1.3f);
            }
            case BlockDominion.FX_DROP -> {
                Ring r = rings.remove(m.entity);
                shots.removeIf(s -> s.entity == m.entity);
                Minecraft mc = Minecraft.getInstance();
                Entity who = mc.level == null ? null : mc.level.getEntity(m.entity);
                if (r == null) break;
                for (Map.Entry<Integer, Orb> e : r.orbs.entrySet()) {
                    Vec3 p = who != null ? BlockDominion.orbit(who.getX(), who.getY(), who.getZ(), e.getKey(), t - r.start)
                            : new Vec3(e.getValue().fx, e.getValue().fy, e.getValue().fz);
                    bits.add(new Bit(e.getValue().state, (float) p.x, (float) p.y, (float) p.z, t));
                }
            }
            default -> { }
        }
    }

    @Override
    public void tick(Minecraft mc) {
        int t = now();
        shots.removeIf(s -> t - s.start > 60);
        bits.removeIf(b -> t - b.at > 24);
        if (mc.level != null) rings.entrySet().removeIf(e -> mc.level.getEntity(e.getKey()) == null || t - e.getValue().start > 1400);
    }

    @Override
    public boolean active() { return !rings.isEmpty() || !shots.isEmpty() || !bits.isEmpty(); }

    @Override
    public void clear() {
        rings.clear();
        shots.clear();
        bits.clear();
    }

    /** Where an orb is now: flying up from the ground into its place, then circling. */
    private static Vec3 place(Entity who, Ring r, int slot, Orb o, float t, float pt) {
        Vec3 base = who.getPosition(pt);
        Vec3 ring = BlockDominion.orbit(base.x, base.y, base.z, slot, t - r.start);
        float u = Fx.clamp01((t - o.at) / 10f);
        if (u >= 1f) return ring;
        float e = Fx.easeOutCubic(u);
        return new Vec3(Mth.lerp(e, o.fx, ring.x), Mth.lerp(e, o.fy, ring.y) + Mth.sin(u * Mth.PI) * 1.5D, Mth.lerp(e, o.fz, ring.z));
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
        for (Map.Entry<Integer, Ring> e : rings.entrySet()) {
            Entity who = mc.level.getEntity(e.getKey());
            if (who == null) continue;
            Ring r = e.getValue();
            for (Map.Entry<Integer, Orb> oe : r.orbs.entrySet()) {
                Vec3 p = place(who, r, oe.getKey(), oe.getValue(), t, pt);
                Draw.glow(add, m, (float) (p.x - cp.x), (float) (p.y - cp.y), (float) (p.z - cp.z), 1.3f, 1f, 0.7f, 0.35f, 0.18f);
            }
            Vec3 b = who.getPosition(pt);
            float k = Fx.clamp01(r.orbs.size() / (float) BlockDominion.CAPACITY);
            Draw.ring(add, m, (float) (b.x - cp.x), (float) (b.y - cp.y) + 0.1f, (float) (b.z - cp.z), 0f, 1f, 0f, 3f + 4f * k, t * 0.03f,
                    1f, 0.7f, 0.35f, 0.25f + 0.3f * k);
        }
        for (Shot s : shots) {
            Vec3 p = s.at(t), q = s.at(t - 2.5f);
            Draw.line(add, m, (float) (q.x - cp.x), (float) (q.y - cp.y), (float) (q.z - cp.z), (float) (p.x - cp.x), (float) (p.y - cp.y),
                    (float) (p.z - cp.z), 0.6f, 1f, 0.75f, 0.4f, 0.45f);
            Draw.glow(add, m, (float) (p.x - cp.x), (float) (p.y - cp.y), (float) (p.z - cp.z), 1.8f, 1f, 0.6f, 0.25f, 0.35f);
        }
        for (Bit b : bits) {
            if (b.state != null) continue;
            float u = Fx.clamp01((t - b.at) / 14f), x = b.x - (float) cp.x, y = b.y - (float) cp.y, z = b.z - (float) cp.z;
            Draw.streaks(add, m, x, y, z, 8, 3.5f, u, 0.2f, false, 131L + (long) (b.x * 3f + b.z), 1f, 0.8f, 0.5f, 0.9f);
            Draw.flare(add, m, x, y, z, 1.5f + 3f * u, 1f, 0.85f, 0.6f, 1f - u);
            Draw.glow(add, m, x, y, z, 3f + 4f * u, 1f, 0.55f, 0.2f, 0.6f * (1f - u));
            Draw.gwBurst(Draw.gw(), m, x, y, z, 5f, u, 6501L + (long) (b.x * 3f), 1f, 0.75f, 0.4f, 0.9f);
            Draw.ring(add, m, x, y, z, Draw.lx, Draw.ly, Draw.lz, 1f + 4f * Fx.easeOutCubic(u), 0f, 1f, 0.7f, 0.4f, 0.7f * (1f - u));
        }
    }

    @Override
    public boolean renderBlocks(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !active()) return false;
        Vec3 cp = cam.getPosition();
        BlockRenderDispatcher br = mc.getBlockRenderer();
        BlockPos.MutableBlockPos lp = new BlockPos.MutableBlockPos();
        float t = now() + pt;
        boolean any = false;
        for (Map.Entry<Integer, Ring> e : rings.entrySet()) {
            Entity who = mc.level.getEntity(e.getKey());
            if (who == null) continue;
            Ring r = e.getValue();
            for (Map.Entry<Integer, Orb> oe : r.orbs.entrySet()) {
                Vec3 p = place(who, r, oe.getKey(), oe.getValue(), t, pt);
                float spin = (t - r.start) * (3f + oe.getKey() % 5) + oe.getKey() * 47f;
                block(ps, buf, br, cp, oe.getValue().state, p, 0.7f, spin, LevelRenderer.getLightColor(mc.level, lp.set(p.x, p.y, p.z)));
                any = true;
            }
        }
        for (Shot s : shots) {
            Vec3 p = s.at(t);
            block(ps, buf, br, cp, s.state, p, 0.8f, (t - s.start) * 40f + s.slot * 47f, LevelRenderer.getLightColor(mc.level, lp.set(p.x, p.y, p.z)));
            any = true;
        }
        for (Bit b : bits) {
            if (b.state == null) continue;
            float a = t - b.at;
            Vec3 p = new Vec3(b.x, b.y - 0.04f * a * a, b.z);
            float s = 0.7f * (1f - Fx.clamp01((a - 14f) / 10f));
            if (s <= 0.02f) continue;
            block(ps, buf, br, cp, b.state, p, s, a * 12f, LevelRenderer.getLightColor(mc.level, lp.set(p.x, p.y, p.z)));
            any = true;
        }
        return any;
    }

    private static void block(PoseStack ps, MultiBufferSource.BufferSource buf, BlockRenderDispatcher br, Vec3 cp, BlockState st,
                              Vec3 p, float s, float spin, int light) {
        ps.pushPose();
        ps.translate(p.x - cp.x, p.y - cp.y, p.z - cp.z);
        ps.mulPose(Axis.YP.rotationDegrees(spin));
        ps.mulPose(Axis.XP.rotationDegrees(spin * 0.6f));
        ps.scale(s, s, s);
        ps.translate(-0.5D, -0.5D, -0.5D);
        br.renderSingleBlock(st, ps, buf, light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
    }
}
