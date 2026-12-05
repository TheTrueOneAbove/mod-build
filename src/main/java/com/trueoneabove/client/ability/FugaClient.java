package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trueoneabove.Packets;
import com.trueoneabove.Platform;
import com.trueoneabove.ability.Fuga;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fuga on this client: the flame arrow forming in the caster's hand, its flight, the fireball where it strikes, the
 * spires of rock it heaves up, the column of fire and the ring of fire rolling out.
 */
final class FugaClient extends Part {
    private static final int SIDES = Platform.ANDROID ? 14 : 24;
    private static final int FLAMES = Platform.ANDROID ? 24 : 48;
    private static final int SPIRES = 16;
    private static final BlockState[] SPIRE = {
            Blocks.BLACKSTONE.defaultBlockState(), Blocks.BASALT.defaultBlockState(), Blocks.MAGMA_BLOCK.defaultBlockState(),
            Blocks.DEEPSLATE.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState()};

    private static final class Charge {
        final int start;
        int readyAt = -1;

        Charge(int start) { this.start = start; }
    }

    private static final class Flight {
        final Vec3 from, to;
        final int start;

        Flight(Vec3 from, Vec3 to, int start) { this.from = from; this.to = to; this.start = start; }
    }

    private static final class Impact {
        final float x, y, z, r, hx, hy, hz;
        final int at;
        /** Spires: dx, dz, height, width (per spire). */
        final int[] spire = new int[SPIRES * 4];

        Impact(float x, float y, float z, float r, float hx, float hy, float hz, int at) {
            this.x = x; this.y = y; this.z = z; this.r = r; this.hx = hx; this.hy = hy; this.hz = hz; this.at = at;
            for (int i = 0; i < SPIRES; i++) {
                long s = (long) (x * 31f) * 7919L + (long) (z * 31f) * 104729L + i;
                float ang = Draw.hash(s) * Mth.TWO_PI, d = r * (0.25f + 0.5f * Draw.hash(s + 1L));
                spire[i * 4] = Math.round(Mth.cos(ang) * d);
                spire[i * 4 + 1] = Math.round(Mth.sin(ang) * d);
                spire[i * 4 + 2] = 12 + (int) (Draw.hash(s + 2L) * 31f);
                spire[i * 4 + 3] = 1 + (int) (Draw.hash(s + 3L) * 2f);
            }
        }
    }

    private final Map<Integer, Charge> charges = new HashMap<>();
    private final Map<Integer, Flight> flights = new HashMap<>();
    private final List<Impact> impacts = new ArrayList<>();

    private static int now() { return AbilityClient.tick; }

    @Override
    public void fx(Packets.AbilityFx m) {
        int t = now();
        switch (m.kind) {
            case Fuga.FX_CHARGE -> charges.put(m.entity, new Charge(t));
            case Fuga.FX_READY -> {
                Charge c = charges.get(m.entity);
                if (c != null) c.readyAt = t;
            }
            case Fuga.FX_CANCEL -> charges.remove(m.entity);
            case Fuga.FX_LAUNCH -> {
                charges.remove(m.entity);
                AbilityClient.accent(new Vec3(m.x, m.y, m.z), 5f, 1f, 0.6f, 0.25f, 0, com.trueoneabove.Sfx.HIT_HEAVY_S.get(), 1.5f, 0.85f);
                if (m.f.length >= 3) flights.put(m.entity, new Flight(new Vec3(m.x, m.y, m.z), new Vec3(m.f[0], m.f[1], m.f[2]), t));
            }
            case Fuga.FX_IMPACT -> {
                flights.remove(m.entity);
                if (m.f.length >= 4) {
                    impacts.add(new Impact((float) m.x, (float) m.y, (float) m.z, m.f[0], m.f[1], m.f[2], m.f[3], t + Fuga.TRANSITION));
                    Vec3 at = new Vec3(m.x, m.y, m.z);
                    AbilityClient.punch(at, 0.9f, 0.5f, 140f, Fuga.TRANSITION, 1f, 0.8f, 0.5f);
                    AbilityClient.punch(at, 2.0f, 1f, 220f, Fuga.TRANSITION + Fuga.ORB, 1f, 0.85f, 0.6f);
                    AbilityClient.rumble(at, 1.0f, 240f, Fuga.TRANSITION + Fuga.ORB, 200);
                }
            }
            default -> { }
        }
    }

    @Override
    public void tick(Minecraft mc) {
        int t = now();
        charges.values().removeIf(c -> t - c.start > 1300);
        flights.values().removeIf(f -> t - f.start > 80);
        impacts.removeIf(i -> t - i.at > Fuga.END + 6);
        if (mc.player != null && charges.containsKey(mc.player.getId())) mc.player.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public boolean active() { return !charges.isEmpty() || !flights.isEmpty() || !impacts.isEmpty(); }

    @Override
    public void clear() {
        charges.clear();
        flights.clear();
        impacts.clear();
    }

    private static Vec3 hand(Entity e, float pt) {
        return e.getEyePosition(pt).add(e.getViewVector(pt).scale(1.1D)).add(0.0D, -0.3D, 0.0D);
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
        float t = now() + pt;
        for (Map.Entry<Integer, Charge> e : charges.entrySet()) {
            Entity who = mc.level.getEntity(e.getKey());
            if (who == null) continue;
            Charge ch = e.getValue();
            float age = t - ch.start, k = Fx.clamp01(age / Fuga.CHARGE);
            Vec3 h = hand(who, pt), look = who.getViewVector(pt);
            float x = (float) (h.x - cp.x), y = (float) (h.y - cp.y), z = (float) (h.z - cp.z);
            float lx = (float) look.x, ly = (float) look.y, lz = (float) look.z;
            // the arrow drawing itself out of the fire
            float len = 0.4f + 2.2f * k;
            Draw.line(add, m, x - lx * len * 0.4f, y - ly * len * 0.4f, z - lz * len * 0.4f, x + lx * len, y + ly * len, z + lz * len,
                    0.25f + 0.2f * k, 1f, 0.85f, 0.5f, 0.6f + 0.4f * k);
            Draw.line(add, m, x - lx * len * 0.5f, y - ly * len * 0.5f, z - lz * len * 0.5f, x + lx * len * 1.1f, y + ly * len * 1.1f, z + lz * len * 1.1f,
                    0.9f + 0.8f * k, 1f, 0.4f, 0.1f, 0.35f + 0.3f * k);
            Draw.glow(add, m, x, y, z, 1f + 2.5f * k, 1f, 0.45f, 0.1f, 0.35f + 0.35f * k);
            Draw.ring(add, m, x, y, z, lx, ly, lz, 0.6f + 0.7f * k, age * 0.15f, 1f, 0.5f, 0.15f, 0.5f * k);
            // embers drawn into it
            for (int i = 0; i < 10; i++) {
                float s = ((age * 0.04f + i * 0.1f) % 1f), a = i * 2.39996f + age * 0.05f, d = (1f - s) * 2.5f;
                Draw.flare(add, m, x + Mth.cos(a) * d, y + Mth.sin(a * 1.3f) * d * 0.6f, z + Mth.sin(a) * d, 0.12f, 1f, 0.6f, 0.2f, 0.9f * s);
            }
            if (ch.readyAt >= 0) {
                float flick = 0.75f + 0.25f * Mth.sin(age * 1.7f);
                Draw.flare(add, m, x + lx * len, y + ly * len, z + lz * len, 1.2f * flick, 1f, 0.95f, 0.8f, 0.9f);
                float burst = Fx.clamp01((t - ch.readyAt) / 12f);
                if (burst < 1f) Draw.ring(add, m, x, y, z, lx, ly, lz, 0.8f + 4f * Fx.easeOutCubic(burst), 0f, 1f, 0.7f, 0.3f, 0.9f * (1f - burst));
            }
        }
        for (Flight f : flights.values()) {
            float age = t - f.start;
            Vec3 p = Fuga.arrowPosition(f.from, f.to, age);
            Vec3 dir = f.to.subtract(f.from).normalize();
            float x = (float) (p.x - cp.x), y = (float) (p.y - cp.y), z = (float) (p.z - cp.z);
            float dx = (float) dir.x, dy = (float) dir.y, dz = (float) dir.z;
            Draw.line(add, m, x - dx * 4f, y - dy * 4f, z - dz * 4f, x + dx, y + dy, z + dz, 0.5f, 1f, 0.95f, 0.75f, 1f);
            Draw.line(add, m, x - dx * 12f, y - dy * 12f, z - dz * 12f, x, y, z, 1.8f, 1f, 0.45f, 0.1f, 0.6f);
            Draw.flare(add, m, x, y, z, 2.2f, 1f, 0.8f, 0.4f, 1f);
            for (int k = 1; k <= 8; k++) {
                Vec3 q = Fuga.arrowPosition(f.from, f.to, Math.max(0f, age - k * 0.6f));
                Draw.glow(add, m, (float) (q.x - cp.x), (float) (q.y - cp.y), (float) (q.z - cp.z), 2.5f + k * 0.4f, 1f, 0.4f, 0.08f, 0.35f * (1f - k / 9f));
            }
        }
        for (Impact i : impacts) drawImpact(add, m, cp, i, t - i.at);
    }

    private static void drawImpact(VertexConsumer add, Matrix4f m, Vec3 cp, Impact i, float a) {
        float x = i.x - (float) cp.x, y = i.y - (float) cp.y, z = i.z - (float) cp.z;
        if (a < 0f) {
            // the arrow has struck: fire blooms where it went in
            float u = 1f + a / Fuga.TRANSITION;
            float hx = i.hx - (float) cp.x, hy = i.hy - (float) cp.y, hz = i.hz - (float) cp.z;
            Draw.flare(add, m, hx, hy, hz, 3f + 8f * u, 1f, 0.85f, 0.55f, 1f);
            Draw.glow(add, m, hx, hy, hz, 6f + 14f * u, 1f, 0.45f, 0.1f, 0.6f);
            Draw.ring(add, m, x, y + 0.2f, z, 0f, 1f, 0f, 2f + i.r * 0.5f * u, a * 0.1f, 1f, 0.5f, 0.15f, 0.7f * (1f - u * 0.5f));
            return;
        }
        if (a < Fuga.ORB) {
            // the fireball swells over the ground
            float u = Fx.smooth(a / Fuga.ORB), ro = 1.5f + 6.5f * u, oy = y + 2f + ro;
            Draw.glow(add, m, x, oy, z, ro * 1.4f, 1f, 0.95f, 0.8f, 0.9f);
            Draw.glow(add, m, x, oy, z, ro * 2.4f, 1f, 0.6f, 0.15f, 0.7f);
            Draw.glow(add, m, x, oy, z, ro * 4.5f, 1f, 0.3f, 0.05f, 0.4f);
            Draw.flare(add, m, x, oy, z, ro * 1.1f, 1f, 1f, 0.9f, 0.85f);
            for (int k = 0; k < 3; k++) {
                float tilt = k * 1.05f + a * 0.03f;
                Draw.ring(add, m, x, oy, z, Mth.cos(tilt), 0.4f, Mth.sin(tilt), ro * (1.3f + 0.25f * k), a * 0.12f * (k + 1), 1f, 0.55f, 0.15f, 0.7f);
            }
            Draw.ring(add, m, x, y + 0.2f, z, 0f, 1f, 0f, i.r * 0.6f * u + 2f, a * 0.02f, 1f, 0.4f, 0.1f, 0.6f);
            Draw.glow(add, m, x, y + 0.5f, z, i.r * 0.8f * u + 3f, 1f, 0.3f, 0.05f, 0.3f);
            return;
        }
        // the column of fire
        float rc = Fuga.columnRadius(a), h = Fuga.COLUMN_HEIGHT * Fx.smooth((a - Fuga.ORB) / 14f);
        float burst = 1f - Fx.clamp01((a - Fuga.ORB) / 24f);
        Draw.streaks(add, m, x, y + 4f, z, 44, i.r * 2.4f, Fx.clamp01((a - Fuga.ORB) / 40f), 3f, true, 6203L, 1f, 0.6f, 0.2f, 0.9f);
        Draw.gwBurst(Draw.gw(), m, x, y + 1f, z, i.r * 1.5f, Fx.clamp01((a - Fuga.ORB) / 60f), 3307L, 1f, 0.55f, 0.2f, 1f);
        if (burst > 0f) {
            Draw.flare(add, m, x, y + 6f, z, 20f + 60f * (1f - burst), 1f, 0.95f, 0.8f, burst);
            Draw.glow(add, m, x, y + 6f, z, 40f + 120f * (1f - burst), 1f, 0.55f, 0.15f, 0.8f * burst);
        }
        if (rc > 0.2f && h > 0.5f) {
            float top = y + h, bottom = y - 4f;
            float w = Math.max(2f, Mth.TWO_PI * rc / SIDES * 1.3f);
            for (int s = 0; s < SIDES; s++) {
                float ang = s * Mth.TWO_PI / SIDES + a * 0.01f;
                float px = x + Mth.cos(ang) * rc, pz = z + Mth.sin(ang) * rc;
                Draw.line(add, m, px, bottom, pz, px, top, pz, w, 1f, 0.35f, 0.06f, 0.24f);
            }
            for (int s = 0; s < SIDES / 2; s++) {
                float ang = s * Mth.TWO_PI / (SIDES / 2f) - a * 0.015f;
                float px = x + Mth.cos(ang) * rc * 0.55f, pz = z + Mth.sin(ang) * rc * 0.55f;
                Draw.line(add, m, px, bottom, pz, px, top, pz, w * 0.8f, 1f, 0.65f, 0.2f, 0.2f);
            }
            Draw.line(add, m, x, bottom, z, x, top, z, Math.max(4f, rc * 0.3f), 1f, 0.95f, 0.75f, 0.5f);
            for (int j = 0; j < 10; j++) {
                float k = j / 9f, ry = y + h * k * k;
                Draw.ring(add, m, x, ry, z, 0f, 1f, 0f, rc * (1.02f + 0.04f * Mth.sin(a * 0.3f + j)), a * 0.02f * (j % 2 == 0 ? 1f : -1f),
                        1f, 0.5f, 0.12f, 0.4f * (1f - 0.6f * k));
            }
            // tongues of flame climbing it
            for (int f = 0; f < FLAMES; f++) {
                float hs = Draw.hash(f * 977L + 13L), ang = hs * Mth.TWO_PI * 5f + a * 0.02f, rr = rc * Mth.sqrt(Draw.hash(f * 31L + 7L));
                float fy = ((a * (2f + 3f * Draw.hash(f * 7L)) + hs * h) % Math.max(1f, Math.min(h, 160f)));
                float fade = 1f - fy / Math.min(h, 160f);
                Draw.glow(add, m, x + Mth.cos(ang) * rr, y + fy, z + Mth.sin(ang) * rr, 4f + rc * 0.15f, 1f, 0.45f + 0.3f * fade, 0.1f, 0.35f * fade);
            }
            Draw.ring(add, m, x, y + 0.3f, z, 0f, 1f, 0f, rc * 1.05f, -a * 0.02f, 1f, 0.8f, 0.4f, 0.85f);
            Draw.glow(add, m, x, y + 2f, z, rc * 2.2f, 1f, 0.35f, 0.05f, 0.35f);
        }
        // the ring of fire rolling out
        float ring = Fuga.outflowRadius(a);
        if (ring > 0f) {
            float fade = 1f - Fx.clamp01((ring - i.r * 0.6f) / i.r);
            Draw.ring(add, m, x, y + 0.6f, z, 0f, 1f, 0f, ring, a * 0.01f, 1f, 0.5f, 0.1f, 0.85f * fade);
            Draw.ring(add, m, x, y + 2.5f, z, 0f, 1f, 0f, ring * 0.97f, -a * 0.01f, 1f, 0.3f, 0.05f, 0.5f * fade);
        }
    }

    // ------------------------------------------------------------------ rock

    @Override
    public boolean renderBlocks(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || impacts.isEmpty()) return false;
        Vec3 cp = cam.getPosition();
        BlockRenderDispatcher br = mc.getBlockRenderer();
        float t = now() + pt;
        boolean any = false;
        BlockPos.MutableBlockPos lp = new BlockPos.MutableBlockPos();
        for (Impact i : impacts) {
            float a = t - i.at;
            // spires of rock heaved up round the orb, melting back into the column when it bursts
            float up = Fx.easeOutCubic((a - 8f) / 30f) * (1f - Fx.smooth((a - Fuga.ORB) / 24f));
            if (up <= 0.01f) continue;
            if ((i.x - cp.x) * (i.x - cp.x) + (i.z - cp.z) * (i.z - cp.z) > 256.0D * 256.0D) continue;
            for (int s = 0; s < SPIRES; s++) {
                int dx = i.spire[s * 4], dz = i.spire[s * 4 + 1], hgt = i.spire[s * 4 + 2], wid = i.spire[s * 4 + 3];
                float bx = i.x + dx, bz = i.z + dz;
                float risen = hgt * up;
                int light = LevelRenderer.getLightColor(mc.level, lp.set(bx, i.y + 2, bz));
                float leanX = (Draw.hash(s * 17L) - 0.5f) * 0.12f, leanZ = (Draw.hash(s * 23L) - 0.5f) * 0.12f;
                for (int k = Math.max(0, (int) Math.floor(hgt - risen) - 1); k < hgt; k++) {
                    float sz = Math.max(0.35f, wid * (1f - k / (float) hgt));
                    ps.pushPose();
                    ps.translate(bx + leanX * k - cp.x, i.y + k - hgt + risen - cp.y, bz + leanZ * k - cp.z);
                    ps.mulPose(Axis.YP.rotationDegrees(s * 37f + k * 11f));
                    ps.scale(sz, 1.02f, sz);
                    ps.translate(-0.5D, 0.0D, -0.5D);
                    br.renderSingleBlock(SPIRE[(s + k / 4) % SPIRE.length], ps, buf, light, OverlayTexture.NO_OVERLAY);
                    ps.popPose();
                }
            }
            any = true;
        }
        return any;
    }
}
