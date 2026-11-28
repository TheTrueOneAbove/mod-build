package com.trueoneabove.client;

import com.trueoneabove.TOAConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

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

    public static void onRealityBreak(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        ClientState.addHole(x, y, z);

        double dist = mc.player.position().distanceTo(new Vec3(x, y, z));
        float near = Mth.clamp(1f - (float) (dist / 48.0), 0f, 1f);
        ClientState.addShake(1.5f * near);
        ClientState.fovKick += 22f * near;
        ClientState.flash(1.0f * near, 1f, 1f, 1f);
        if (dist < 32) {
            ClientState.impactStart = ClientState.tick;
            ClientState.makeShatter(ClientState.tick * 31L + (long) x);
        }

        double density = TOAConfig.PARTICLES.get();
        RandomSource rnd = mc.level.random;
        int burst = (int) (70 * density);
        for (int i = 0; i < burst; i++) {
            double ax = rnd.nextGaussian(), ay = rnd.nextGaussian(), az = rnd.nextGaussian();
            double len = Math.sqrt(ax * ax + ay * ay + az * az) + 1e-6;
            double sp = 0.35 + rnd.nextDouble() * 0.5;
            mc.level.addParticle(ParticleTypes.END_ROD, x, y, z, ax / len * sp, ay / len * sp, az / len * sp);
        }
        if (density > 0) {
            mc.level.addParticle(ParticleTypes.FLASH, x, y, z, 0, 0, 0);
            mc.level.addParticle(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 0, 0, 0);
        }
    }
}
