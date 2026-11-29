package com.trueoneabove.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** All client-side effect state. Only touched from the client thread. */
public final class ClientState {
    private ClientState() {}

    public static int tick;

    public static final Map<UUID, Ascension> ASCENSIONS = new HashMap<>();
    public static final List<Hole> HOLES = new ArrayList<>();

    public static float shake, prevShake;
    public static float fovKick, prevFovKick;
    public static float flashA, prevFlashA;
    public static float flashR = 1f, flashG = 1f, flashB = 1f;

    public static int impactStart = -1000;
    public static int shatterStart = -1000;
    public static float shatterPower;
    /** angle, length (fraction of screen diagonal), thickness, origin offset (fraction), origin angle */
    public static float[][] shatter = new float[0][];

    /** 0 = Low, 1 = Medium, 2 = High; refreshed every client tick from the config. */
    public static int quality = 2;

    public static float particleScale() { return quality == 0 ? 0.35f : quality == 1 ? 0.65f : 1f; }

    public static int punchCooldown;
    public static CameraType prevCamera;

    public static final class Ascension {
        public final int start;
        public final int duration;
        public double startY;
        public float bodyYaw;
        public boolean init;

        Ascension(int start, int duration) { this.start = start; this.duration = duration; }
    }

    public static final class Hole {
        public final double x, y, z;
        public final int start;
        public final UUID puncher;
        /** u0, v0, u1, v1, dist0, dist1, width */
        public final float[][] cracks;

        Hole(double x, double y, double z, int start, UUID puncher) {
            this.x = x; this.y = y; this.z = z; this.start = start; this.puncher = puncher;
            this.cracks = makeCracks(new Random(Double.hashCode(x) * 31L + Double.hashCode(z) * 17L + start));
        }
    }

    private static float[][] makeCracks(Random rnd) {
        List<float[]> out = new ArrayList<>();
        int mainCount = 12;
        for (int i = 0; i < mainCount; i++) {
            float a = (i + rnd.nextFloat() * 0.6f) * (float) (Math.PI * 2) / mainCount;
            float r0 = 0.5f;
            float u = r0 * (float) Math.cos(a), v = r0 * (float) Math.sin(a);
            int steps = 6 + rnd.nextInt(3);
            for (int s = 0; s < steps; s++) {
                float len = 0.9f + rnd.nextFloat() * 1.6f;
                a += (rnd.nextFloat() - 0.5f) * 0.7f;
                float nu = u + len * (float) Math.cos(a), nv = v + len * (float) Math.sin(a);
                float w = 0.09f * (1f - 0.6f * s / steps);
                out.add(seg(u, v, nu, nv, w));
                if (rnd.nextFloat() < 0.35f) {
                    float ba = a + (rnd.nextBoolean() ? 1f : -1f) * (0.5f + rnd.nextFloat() * 0.7f);
                    float bu = u, bv = v;
                    for (int k = 0; k < 3; k++) {
                        float bl = 0.6f + rnd.nextFloat() * 0.7f;
                        ba += (rnd.nextFloat() - 0.5f) * 0.8f;
                        float nbu = bu + bl * (float) Math.cos(ba), nbv = bv + bl * (float) Math.sin(ba);
                        out.add(seg(bu, bv, nbu, nbv, w * 0.55f));
                        bu = nbu; bv = nbv;
                    }
                }
                u = nu; v = nv;
            }
        }
        return out.toArray(new float[0][]);
    }

    private static float[] seg(float u0, float v0, float u1, float v1, float w) {
        return new float[]{u0, v0, u1, v1, (float) Math.hypot(u0, v0), (float) Math.hypot(u1, v1), w};
    }

    public static void startAscension(UUID id, int duration) {
        ASCENSIONS.put(id, new Ascension(tick, duration));
    }

    public static void addHole(double x, double y, double z, UUID puncher) {
        HOLES.add(new Hole(x, y, z, tick, puncher));
        if (HOLES.size() > 4) HOLES.remove(0);
    }

    public static void makeShatter(long seed) {
        Random rnd = new Random(seed);
        List<float[]> lines = new ArrayList<>();
        int n = 14;
        for (int i = 0; i < n; i++) {
            float a = (i + rnd.nextFloat() * 0.8f) * (float) (Math.PI * 2) / n;
            float len = 0.35f + rnd.nextFloat() * 0.85f;
            lines.add(new float[]{a, len, 1.5f, 0f, 0f});
            int branches = 1 + rnd.nextInt(2);
            for (int b = 0; b < branches; b++) {
                float off = len * (0.25f + rnd.nextFloat() * 0.55f);
                float ba = a + (rnd.nextBoolean() ? 1f : -1f) * (0.45f + rnd.nextFloat() * 0.6f);
                lines.add(new float[]{ba, len * (0.2f + rnd.nextFloat() * 0.3f), 1f, off, a});
            }
        }
        shatter = lines.toArray(new float[0][]);
        shatterStart = tick;
    }

    public static void addShake(float amount) { shake = Math.min(2.5f, shake + amount); }

    public static void flash(float amount, float r, float g, float b) {
        flashA = Math.max(flashA, amount);
        flashR = r; flashG = g; flashB = b;
    }

    /** Called once per client tick. */
    public static void decay() {
        prevShake = shake; prevFovKick = fovKick; prevFlashA = flashA;
        shake *= 0.88f; if (shake < 0.002f) shake = 0f;
        fovKick *= 0.90f; if (Math.abs(fovKick) < 0.01f) fovKick = 0f;
        flashA *= 0.86f; if (flashA < 0.004f) flashA = 0f;
        if (punchCooldown > 0) punchCooldown--;
    }

    public static Ascension localAscension(Minecraft mc) {
        return mc.player == null ? null : ASCENSIONS.get(mc.player.getUUID());
    }

    public static void clear() {
        ASCENSIONS.clear();
        HOLES.clear();
        shake = prevShake = fovKick = prevFovKick = flashA = prevFlashA = 0f;
        impactStart = shatterStart = -1000;
        prevCamera = null;
        punchCooldown = 0;
    }
}
