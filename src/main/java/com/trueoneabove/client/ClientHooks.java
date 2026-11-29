package com.trueoneabove.client;

import com.trueoneabove.TOAConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** Entry points for server -> client packets. Only ever loaded on the client. */
public final class ClientHooks {
    private ClientHooks() {}

    public static void onAscend(UUID id, int duration) {
        Minecraft mc = Minecraft.getInstance();
        boolean local = mc.player != null && mc.player.getUUID().equals(id);
        if (local && ClientState.localAscension(mc) == null && ClientState.prevCamera == null) {
            ClientState.prevCamera = mc.options.getCameraType();
            if (TOAConfig.CINEMATIC_CAMERA.get()) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
        }
        ClientState.startAscension(id, duration);
        if (local) {
            ClientState.flash(0.9f, 1f, 1f, 1f);
            ClientState.addShake(0.4f);
        }
    }

    public static void onEmpower(UUID id, int kind, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        boolean local = mc.player.getUUID().equals(id);
        if (ticks <= 0) {
            com.trueoneabove.Powers.REMOTE.remove(id);
            ClientState.AURA_KIND.remove(id);
            return;
        }
        com.trueoneabove.Powers.REMOTE.put(id, System.currentTimeMillis() + ticks * 50L);
        if (kind >= 0 || !ClientState.AURA_KIND.containsKey(id)) ClientState.AURA_KIND.put(id, kind);
        if (kind < 0) return;
        ClientState.startEmpower(id, kind);
        if (local) {
            net.minecraft.world.item.Item item = kind == 0 ? com.trueoneabove.ModContent.FLARIAL.get() : com.trueoneabove.ModContent.ATLAS.get();
            mc.gameRenderer.displayItemActivation(new net.minecraft.world.item.ItemStack(item));
            ClientState.addShake(0.9f);
            ClientState.fovKick += 14f;
            if (kind == 0) ClientState.flash(0.8f, 1f, 0.62f, 0.3f); else ClientState.flash(0.8f, 0.45f, 0.85f, 1f);
            com.trueoneabove.TrueOneAboveMod.PACKET_HANDLER.sendToServer(
                    new com.trueoneabove.Packets.SetDestination(effectiveDestination()));
        }
    }

    /** What rifts should lead to: JayRSky if that tab's switch is on, otherwise the Config tab's choice. */
    public static String effectiveDestination() {
        return TOAConfig.RIFT_TO_JAYRSKY.get() ? com.trueoneabove.ModContent.JAYRSKY_ID.toString() : TOAConfig.DESTINATION.get();
    }

    public static void onDomain(UUID caster, double x, double y, double z, int duration) {
        if (Minecraft.getInstance().level == null) return;
        ClientState.startDomain(caster, x, y, z, duration);
    }

    public static void onRealityBreak(double x, double y, double z, UUID puncher) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        ClientState.Hole hole = ClientState.addHole(x, y, z, puncher);
        hole.gcracks = makeGroundCracks(mc.level, hole, mc.player);

        double dist = mc.player.position().distanceTo(new Vec3(x, y, z));
        float near = Mth.clamp(1f - (float) (dist / 48.0), 0f, 1f);
        ClientState.addShake(1.5f * near);
        ClientState.fovKick += 22f * near;
        ClientState.flash(1.0f * near, 1f, 1f, 1f);
        if (dist < 32) {
            ClientState.impactStart = ClientState.tick;
        }

        double density = TOAConfig.PARTICLES.get() * ClientState.particleScale();
        RandomSource rnd = mc.level.random;
        int burst = (int) (36 * density);
        for (int i = 0; i < burst; i++) {
            double ax = rnd.nextGaussian(), ay = rnd.nextGaussian(), az = rnd.nextGaussian();
            double len = Math.sqrt(ax * ax + ay * ay + az * az) + 1e-6;
            double sp = 0.35 + rnd.nextDouble() * 0.5;
            mc.level.addParticle(ParticleTypes.END_ROD, x, y, z, ax / len * sp, ay / len * sp, az / len * sp);
        }
        if (density > 0) {
            mc.level.addParticle(ParticleTypes.FLASH, x, y, z, 0, 0, 0);
        }
    }

    // ---------------------------------------------------------------- ground cracks

    private static float groundAt(Level lv, double x, double z, double gy, Entity ctx) {
        BlockHitResult r = lv.clip(new ClipContext(new Vec3(x, gy + 2.5, z), new Vec3(x, gy - 2.5, z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx));
        return r.getType() == HitResult.Type.BLOCK ? (float) r.getLocation().y : (float) gy;
    }

    /** Branching cracks radiating over the terrain below the rift (built once per hole). */
    private static float[][] makeGroundCracks(Level lv, ClientState.Hole h, Entity ctx) {
        BlockHitResult hit = lv.clip(new ClipContext(new Vec3(h.x, h.y, h.z), new Vec3(h.x, h.y - 20.0, h.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        double gy = hit.getLocation().y;
        int ql = ClientState.quality;
        int mains = ql == 0 ? 8 : (ql == 1 ? 12 : 16);
        Random rnd = new Random(Double.hashCode(h.x) * 31L + Double.hashCode(h.z) * 17L + h.start);
        List<float[]> out = new ArrayList<>();
        for (int i = 0; i < mains; i++) {
            float a = (i + rnd.nextFloat() * 0.6f) * (float) (Math.PI * 2) / mains;
            float u = 1.1f * (float) Math.cos(a), v = 1.1f * (float) Math.sin(a);
            float uy = groundAt(lv, h.x + u, h.z + v, gy, ctx);
            int steps = 6 + rnd.nextInt(3);
            for (int s = 0; s < steps; s++) {
                float len = 0.9f + rnd.nextFloat() * 1.5f;
                a += (rnd.nextFloat() - 0.5f) * 0.7f;
                float nu = u + len * (float) Math.cos(a), nv = v + len * (float) Math.sin(a);
                float ny = groundAt(lv, h.x + nu, h.z + nv, gy, ctx);
                float w = 0.13f * (1f - 0.6f * s / steps);
                out.add(seg(h, u, uy, v, nu, ny, nv, w));
                if (ql > 0 && rnd.nextFloat() < 0.35f) {
                    float ba = a + (rnd.nextBoolean() ? 1f : -1f) * (0.5f + rnd.nextFloat() * 0.7f);
                    float bu = u, bv = v, by = uy;
                    for (int k = 0; k < 3; k++) {
                        float bl = 0.6f + rnd.nextFloat() * 0.7f;
                        ba += (rnd.nextFloat() - 0.5f) * 0.8f;
                        float nbu = bu + bl * (float) Math.cos(ba), nbv = bv + bl * (float) Math.sin(ba);
                        float nby = groundAt(lv, h.x + nbu, h.z + nbv, gy, ctx);
                        out.add(seg(h, bu, by, bv, nbu, nby, nbv, w * 0.55f));
                        bu = nbu; bv = nbv; by = nby;
                    }
                }
                u = nu; v = nv; uy = ny;
            }
        }
        return out.toArray(new float[0][]);
    }

    private static float[] seg(ClientState.Hole h, float u0, float y0, float v0, float u1, float y1, float v1, float w) {
        return new float[]{u0, (float) (y0 - h.y), v0, u1, (float) (y1 - h.y), v1,
                (float) Math.hypot(u0, v0), (float) Math.hypot(u1, v1), w};
    }
}
