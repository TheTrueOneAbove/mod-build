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
    public static boolean destSent;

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
        /** Ground cracks, relative to the hole: x0,y0,z0,x1,y1,z1, dist0, dist1, width. Null if no ground nearby. */
        public float[][] gcracks;

        Hole(double x, double y, double z, int start, UUID puncher) {
            this.x = x; this.y = y; this.z = z; this.start = start; this.puncher = puncher;
        }
    }

    public static void startAscension(UUID id, int duration) {
        ASCENSIONS.put(id, new Ascension(tick, duration));
    }

    public static Hole addHole(double x, double y, double z, UUID puncher) {
        Hole h = new Hole(x, y, z, tick, puncher);
        HOLES.add(h);
        if (HOLES.size() > 4) HOLES.remove(0);
        return h;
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
        impactStart = -1000;
        destSent = false;
        prevCamera = null;
        punchCooldown = 0;
    }
}
