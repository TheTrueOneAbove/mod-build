package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trueoneabove.Packets;
import com.trueoneabove.ability.SpatialPath;
import com.trueoneabove.client.Fx;
import com.trueoneabove.client.FxRenderTypes;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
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
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Spatial Path on this client: the field's shimmer, its ripples where things strike it, and the ground parting. */
final class SpatialPathClient extends Part {
    private static final class Aura {
        final int start;
        int last, end = -1;

        Aura(int start) { this.start = start; this.last = start; }
    }

    private static final class Vis {
        final BlockState state;
        final BlockPos pos;
        final int owner, born;
        final double ax, ay, az;
        final float h;
        int back = -1;

        Vis(BlockState state, BlockPos pos, int owner, int born, double ax, double ay, double az) {
            this.state = state; this.pos = pos; this.owner = owner; this.born = born;
            this.ax = ax; this.ay = ay; this.az = az;
            this.h = Draw.hash(pos.asLong());
        }
    }

    private static final class Hit {
        final float x, y, z, nx, ny, nz;
        final int start;

        Hit(float x, float y, float z, float nx, float ny, float nz, int start) {
            this.x = x; this.y = y; this.z = z; this.nx = nx; this.ny = ny; this.nz = nz; this.start = start;
        }
    }

    private final Map<Integer, Aura> auras = new HashMap<>();
    private final Map<Long, Vis> lifted = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();

    private static int now() { return AbilityClient.tick; }

    @Override
    public void fx(Packets.AbilityFx m) {
        int t = now();
        switch (m.kind) {
            case SpatialPath.FX_ON -> {
                auras.put(m.entity, new Aura(t));
                hits.add(new Hit((float) m.x, (float) m.y + 1f, (float) m.z, 0f, 1f, 0f, t));
                AbilityClient.accent(new Vec3(m.x, m.y + 1.0, m.z), 7f, 0.5f, 0.75f, 1f, 0, com.trueoneabove.Sfx.HIT_ARCANE_S.get(), 1.3f, 1.25f);
            }
            case SpatialPath.FX_OFF -> {
                Aura a = auras.get(m.entity);
                if (a != null && a.end < 0) a.end = t;
            }
            case SpatialPath.FX_SYNC -> {
                Aura a = auras.get(m.entity);
                if (a == null || a.end >= 0) auras.put(m.entity, a = new Aura(t - 40));
                a.last = t;
            }
            case SpatialPath.FX_ADD -> {
                for (int i = 0; i < m.l.length && i < m.n.length; i++) {
                    BlockPos bp = BlockPos.of(m.l[i]);
                    lifted.put(m.l[i], new Vis(Block.stateById(m.n[i]), bp, m.entity, t, m.x, m.y, m.z));
                }
            }
            case SpatialPath.FX_RESTORE -> {
                for (long l : m.l) {
                    Vis v = lifted.get(l);
                    if (v != null && v.back < 0) v.back = t;
                }
            }
            case SpatialPath.FX_HIT -> {
                if (m.f.length >= 3 && hits.size() < 64) hits.add(new Hit((float) m.x, (float) m.y, (float) m.z, m.f[0], m.f[1], m.f[2], t));
                if (m.f.length >= 3) AbilityClient.accent(new Vec3(m.x, m.y, m.z), 2.2f, 0.6f, 0.8f, 1f, 0, com.trueoneabove.Sfx.HIT_ARCANE_S.get(), 0.6f, 1.5f);
            }
            default -> { }
        }
    }

    @Override
    public void tick(Minecraft mc) {
        int t = now();
        auras.values().removeIf(a -> (a.end >= 0 && t - a.end > 24) || t - a.last > 70);
        hits.removeIf(h -> t - h.start > 14);
        if (!lifted.isEmpty()) {
            Iterator<Vis> it = lifted.values().iterator();
            while (it.hasNext()) {
                Vis v = it.next();
                if (v.back >= 0 && t - v.back > SpatialPath.RETURN_TICKS + 1) { it.remove(); continue; }
                // lost the packet that called it home: once the real block is back, stop drawing the copy
                if (v.back < 0 && t - v.born > 40 && mc.level != null && (t + v.pos.hashCode()) % 20 == 0
                        && !mc.level.getBlockState(v.pos).isAir()) { it.remove(); continue; }
                if (t - v.born > 12000) it.remove();
            }
        }
    }

    @Override
    public boolean active() { return !auras.isEmpty() || !lifted.isEmpty() || !hits.isEmpty(); }

    @Override
    public void clear() {
        auras.clear();
        lifted.clear();
        hits.clear();
    }

    // ------------------------------------------------------------------ the field

    @Override
    public void render(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Draw.axes(cam);
        Vec3 c = cam.getPosition();
        Matrix4f m = ps.last().pose();
        VertexConsumer add = buf.getBuffer(FxRenderTypes.GATE_ADD);
        float t = now() + pt;
        for (Map.Entry<Integer, Aura> e : auras.entrySet()) {
            Entity who = mc.level.getEntity(e.getKey());
            if (who == null) continue;
            Aura a = e.getValue();
            float in = Fx.smooth((t - a.start) / 10f);
            float out = a.end >= 0 ? 1f - Fx.smooth((t - a.end) / 14f) : 1f;
            float k = in * out;
            if (k <= 0.01f) continue;
            Vec3 p = who.getPosition(pt);
            float x = (float) (p.x - c.x), y = (float) (p.y - c.y), z = (float) (p.z - c.z);
            boolean self = who == mc.player && mc.options.getCameraType().isFirstPerson();
            // a slow ring on the ground and a fainter one at the waist, both turning
            Draw.ring(add, m, x, y + 0.05f, z, 0f, 1f, 0f, 2.6f + 0.15f * Mth.sin(t * 0.08f), t * 0.02f, 0.62f, 0.85f, 1f, 0.45f * k);
            Draw.ring(add, m, x, y + 0.05f, z, 0f, 1f, 0f, 1.7f, -t * 0.035f, 0.8f, 0.92f, 1f, 0.25f * k);
            if (!self) {
                Draw.ring(add, m, x, y + 1.0f, z, 0f, 1f, 0f, 2.3f, t * 0.05f, 0.7f, 0.88f, 1f, 0.12f * k);
                Draw.glow(add, m, x, y + 1.0f, z, 2.4f, 0.55f, 0.75f, 1f, 0.08f * k);
            }
            // the field's edge: three slanted great circles drifting round (a sphere you mostly feel, not see)
            float rad = 2.3f, cy = y + 1.0f;
            int seg = 40;
            for (int ring = 0; ring < 3; ring++) {
                float tilt = 0.9f + ring * 0.35f, turn = t * (0.011f + ring * 0.004f) + ring * 2.1f;
                float ct = Mth.cos(tilt), st = Mth.sin(tilt), cw = Mth.cos(turn), sw = Mth.sin(turn);
                float px = 0, py = 0, pz = 0;
                for (int i = 0; i <= seg; i++) {
                    float ang = i * Mth.TWO_PI / seg;
                    float ox = Mth.cos(ang) * rad, oz = Mth.sin(ang) * rad;
                    float oy = oz * st;
                    oz = oz * ct;
                    float qx = ox * cw - oz * sw, qz = ox * sw + oz * cw;
                    qx += x; float qy = oy + cy; qz += z;
                    if (i > 0) {
                        float shimmer = 0.5f + 0.5f * Mth.sin(ang * 3f + t * 0.2f + ring);
                        Draw.line(add, m, px, py, pz, qx, qy, qz, 0.05f, 0.7f, 0.88f, 1f, (self ? 0.05f : 0.1f) * k * shimmer);
                    }
                    px = qx; py = qy; pz = qz;
                }
            }
        }
        for (Hit h : hits) {
            float u = Fx.clamp01((t - h.start) / 12f);
            float x = h.x - (float) c.x, y = h.y - (float) c.y, z = h.z - (float) c.z;
            float f = 1f - u;
            Draw.ring(add, m, x, y, z, h.nx, h.ny, h.nz, 0.3f + 2.2f * Fx.easeOutCubic(u), u * 2f, 0.75f, 0.9f, 1f, 0.9f * f);
            Draw.ring(add, m, x, y, z, h.nx, h.ny, h.nz, 0.2f + 1.2f * Fx.easeOutCubic(u), -u * 3f, 1f, 1f, 1f, 0.6f * f * f);
            Draw.flare(add, m, x, y, z, 0.4f + 0.9f * f, 0.85f, 0.95f, 1f, f * f);
            Draw.gwBurst(Draw.gw(), m, x, y, z, 3.2f, u, 6301L + (long) (h.x * 5f), 0.7f, 0.9f, 1f, 0.8f);
        }
    }

    // ------------------------------------------------------------------ the ground parting

    @Override
    public boolean renderBlocks(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        if (lifted.isEmpty()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        Vec3 c = cam.getPosition();
        var blocks = mc.getBlockRenderer();
        float t = now() + pt;
        int drawn = 0;
        // each owner's position and heading, once a frame
        Map<Integer, double[]> owners = new HashMap<>();
        for (Vis v : lifted.values()) {
            double bx = v.pos.getX() + 0.5D, by = v.pos.getY() + 0.5D, bz = v.pos.getZ() + 0.5D;
            if ((bx - c.x) * (bx - c.x) + (by - c.y) * (by - c.y) + (bz - c.z) * (bz - c.z) > 96.0D * 96.0D) continue;
            if (++drawn > 900) break;
            double[] o = owners.computeIfAbsent(v.owner, id -> {
                Entity e = mc.level.getEntity(id);
                if (e == null) return null;
                Vec3 p = e.getPosition(pt), look = e.getViewVector(pt);
                double hx = look.x, hz = look.z, hl = Math.sqrt(hx * hx + hz * hz);
                if (hl < 1.0E-3D) { hx = 1.0D; hz = 0.0D; } else { hx /= hl; hz /= hl; }
                return new double[]{p.x, p.y, p.z, hx, hz};
            });
            double px = o != null ? o[0] : v.ax, py = o != null ? o[1] : v.ay, pz = o != null ? o[2] : v.az;
            double hx = o != null ? o[3] : 1.0D, hz = o != null ? o[4] : 0.0D;
            // from the path's spine out to the block, sideways
            double rx = bx - px, rz = bz - pz;
            double along = Mth.clamp(rx * hx + rz * hz, -0.5D, 2.6D);
            double sx = rx - hx * along, sz = rz - hz * along;
            double sd = Math.sqrt(sx * sx + sz * sz);
            if (sd < 0.15D) {
                // straight ahead: lean to the side the block's hash picks
                double side = v.h < 0.5f ? 1.0D : -1.0D;
                sx = -hz * side; sz = hx * side; sd = 0.0D;
            } else {
                sx /= sd; sz /= sd;
            }
            double dy = by - (py + 1.0D);
            float near = Fx.smooth((float) ((3.4D - sd - Math.max(0.0D, Math.abs(dy) - 1.6D) * 0.5D) / 2.2D));
            float open = Fx.easeOutCubic((t - v.born) / 7f);
            float home = v.back >= 0 ? Fx.smooth((t - v.back) / SpatialPath.RETURN_TICKS) : 0f;
            float k = open * (1f - home);
            double push = (0.4D + 1.5D * near) * k;
            double lift = (dy > 1.0D ? 0.4D + 0.9D * near : 0.12D) * k + 0.1D * Math.sin(t * 0.09D + v.h * 6.28D) * k;
            double ox = sx * push, oy = lift, oz = sz * push;
            if (v.back >= 0) {
                // a little spiral on the way home
                double sw = Math.sin(home * Math.PI), ang = home * Math.PI * 2.0D * (v.h < 0.5f ? 1.0D : -1.0D);
                ox += Math.cos(ang) * 0.22D * sw;
                oz += Math.sin(ang) * 0.22D * sw;
                oy += 0.18D * sw;
            }
            // fold outward like a curtain: about the line of travel, away from the spine; overhead ones tip up
            float fold = (float) ((18.0D + 26.0D * near) * k);
            float side = (float) (sx * -hz + sz * hx);
            float wob = Mth.sin(t * 0.07f + v.h * 9f) * 4f * k;
            float sc = 0.97f + 0.03f * home;
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(bx + ox, by + oy, bz + oz));
            ps.pushPose();
            ps.translate(bx + ox - c.x, by + oy - c.y, bz + oz - c.z);
            ps.mulPose(Axis.YP.rotation((float) Math.atan2(hx, hz)));
            ps.mulPose(Axis.ZP.rotationDegrees((side >= 0f ? -fold : fold) + wob));
            ps.mulPose(Axis.XP.rotationDegrees((float) (dy > 1.0D ? -12.0D * near * k : 0.0D) + wob * 0.5f));
            ps.mulPose(Axis.YP.rotation((float) -Math.atan2(hx, hz)));
            ps.scale(sc, sc, sc);
            ps.translate(-0.5D, -0.5D, -0.5D);
            blocks.renderSingleBlock(v.state, ps, buf, light, OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }
        return drawn > 0;
    }
}
