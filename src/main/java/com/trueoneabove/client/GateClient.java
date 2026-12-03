package com.trueoneabove.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trueoneabove.Armor;
import com.trueoneabove.Gate;
import com.trueoneabove.Packets;
import com.trueoneabove.TOAConfig;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ViewportEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The Gate of Babylon, everything you see and hear.
 *
 * Thirty seconds, directed like a film for the one who opens it: the world tints gold and the frame goes wide; they
 * rise into the sky on a pillar of light; the first gate ripples open behind their head, then hundreds more, wave
 * after wave across the sky; weapons slide out of them and pour onto the opponent in an endless barrage, every
 * hit a flash, a ring, sparks and dust, the ground slowly bristling with blades; then every gate fires at once,
 * a colossal gate opens over the opponent, and one sword the size of a tower comes down.
 *
 * Everything is sprites from one 1024px sheet (gates, eight weapons, flares, rings, smoke, sparks), drawn with
 * our own buffers; the caster's view also gets an eleven-shot camera and a film grade (bloom, anamorphic
 * streaks, grade, vignette, grain). Everyone else nearby sees the Gate from where they stand.
 */
public final class GateClient {
    private GateClient() {}

    // ---------------------------------------------------------------- timeline (ticks from the cast)

    static final int DURATION = Gate.DURATION;
    static final int RISE_FROM = 24, RISE_TO = 80;
    static final int OPEN_FROM = 68, OPEN_TO = 200;
    static final int FIRE_START = Gate.FIRE_START, ALL_AT_ONCE = Gate.ALL_AT_ONCE;
    static final int FINALE = Gate.FINALE, FINALE_HIT = Gate.FINALE_HIT;
    static final int CLOSE_FROM = 582;
    /** The last sword: the swords gather and swirl into it, it is forged, drops, stands in its crater, then burns away. */
    static final int SWIRL_FROM = 484, FORGE_FROM = 494, FORGE_TO = 536, DROP_FROM = 542;
    static final int DISSOLVE_FROM = 662, SWORD_GONE = 700;
    /** Ticks before a gate that has fired shows its next blade. */
    static final int RELOAD = 8;
    static final double RISE = 22.0D;
    /** Ticks a weapon takes to slide out of its gate before it flies. */
    static final int EMERGE = 7;
    /** Camera cuts (a quick flash of light on each). */
    private static final int[] CUTS = {80, 150, 215, 280, 345, 410, 470, 520};

    // ---------------------------------------------------------------- the sprite sheet (1024 px)

    static final float T = 1f / 1024f, C128 = 127f * T;

    private static float frameU(int f) { return ((f & 3) * 128 + 0.5f) * T; }
    private static float frameV(int f) { return ((f >> 2) * 128 + 0.5f) * T; }
    static final float GLOW_U = 512.5f * T, GLOW_V = 0.5f * T, FLARE_U = 640.5f * T, RING_U = 768.5f * T,
            SMOKE_U = 896.5f * T, SMOKE2_V = 128.5f * T;
    private static final float SPARK_U0 = 512.5f * T, SPARK_U1 = 543.5f * T, SPARK_V0 = 128.5f * T, SPARK_V1 = 255.5f * T;
    private static final float EMBER_U0 = 544.5f * T, EMBER_U1 = 575.5f * T, EMBER_V0 = 128.5f * T, EMBER_V1 = 159.5f * T;
    private static final float TRAIL_U0 = 0.5f * T, TRAIL_U1 = 31.5f * T, TRAIL_V0 = 768.5f * T, TRAIL_V1 = 1023.5f * T;
    static final float BEAM_U0 = 32.5f * T, BEAM_U1 = 95.5f * T, BEAM_V0 = 768.5f * T, BEAM_V1 = 1023.5f * T, BEAM_VM = 896.5f * T;
    /** The rune dial (256 px) and the rune strip (64 x 256 px). */
    static final float DIAL_U0 = 768.5f * T, DIAL_U1 = 1023.5f * T, DIAL_V0 = 768.5f * T, DIAL_V1 = 1023.5f * T;
    static final float RUNE_U0 = 96.5f * T, RUNE_U1 = 159.5f * T, RUNE_V0 = 768.5f * T, RUNE_V1 = 1023.5f * T;


    // ---------------------------------------------------------------- state

    static final class Portal {
        final double x, y, z;
        final float size, rate;
        final int open, frame;
        final boolean big;
        int variant;
        /** The blade waiting in the gate, and when the gate last fired. */
        float bladeSize;
        int lastFire = -100;
        float acc;
        boolean opened;

        Portal(double x, double y, double z, float size, int open, float rate, int frame, int variant, boolean big) {
            this.x = x; this.y = y; this.z = z; this.size = size; this.open = open; this.rate = rate;
            this.frame = frame; this.variant = variant; this.big = big;
            this.bladeSize = (big ? 1.6f : 0.75f) + 0.25f;
        }
    }

    static final class Sword {
        double sx, sy, sz;
        float dx, dy, dz, dist, speed, launch, size;
        int variant;
        boolean ground;
    }

    static final class Stuck {
        final double x, y, z;
        final float dx, dy, dz, size;
        final int variant, life;
        int born;

        Stuck(double x, double y, double z, float dx, float dy, float dz, float size, int variant, int born, int life) {
            this.x = x; this.y = y; this.z = z; this.dx = dx; this.dy = dy; this.dz = dz; this.size = size;
            this.variant = variant; this.born = born; this.life = life;
        }
    }

    /** A sword swirling from its gate into the giant sword. */
    static final class Swirl {
        final double x, y, z;
        final float born, dur, spin, arc, hgt, size;
        final int variant;

        Swirl(double x, double y, double z, float born, float dur, float spin, float arc, float hgt, float size, int variant) {
            this.x = x; this.y = y; this.z = z; this.born = born; this.dur = dur; this.spin = spin; this.arc = arc;
            this.hgt = hgt; this.size = size; this.variant = variant;
        }
    }

    static final byte FLASH = 0, RING = 1, GROUND_RING = 2, SMOKE = 3, SPARK = 4, EMBER = 5;

    static final class Bit {
        double x, y, z;
        float vx, vy, vz, size, spin;
        float born;
        final int life;
        final byte kind;

        Bit(byte kind, double x, double y, double z, float vx, float vy, float vz, float size, float born, int life, float spin) {
            this.kind = kind; this.x = x; this.y = y; this.z = z; this.vx = vx; this.vy = vy; this.vz = vz;
            this.size = size; this.born = born; this.life = life; this.spin = spin;
        }
    }

    static final class G {
        final UUID caster;
        final int casterId, start;
        final long seed;
        final double ox, oy, oz;
        final float fx, fz;
        final boolean local;
        int targetId, targetTick;
        double tx, ty, tz, ptx, pty, ptz;
        final List<Portal> portals = new ArrayList<>();
        final List<Sword> flying = new ArrayList<>();
        final ArrayDeque<Stuck> stuck = new ArrayDeque<>();
        final List<Bit> bits = new ArrayList<>();
        int end = -1;
        boolean finaleSet, finaleHit;
        /** Where the last sword strikes (ground level), and the crater's size. */
        double ax, ay, az, pax, pay, paz;
        int craterR, craterD;
        final List<Swirl> swirl = new ArrayList<>();
        /** Rings of swords round the caster: radius, orbit speed, plane (two axes), swords in it. */
        float[] ringR = new float[0], ringW = new float[0], ringPh = new float[0], ringAx = new float[0];
        int[] ringN = new int[0];
        float ink;
        /** The two flanking giant swords: pseudo-gates drawn by the same model, striking a little after the main one. */
        G[] flank = new G[2];
        /** A curved wall of swords behind the caster (x, y, z each), and a ceiling of dark cloud (x, z, size). */
        float[] wall = new float[0], cloud = new float[0];
        float shake, flash;
        /**
         * The wait for the caster's word: the story clock stands at Gate.WAIT_AT while holding. held counts the ticks
         * it stood still (so the story age is the time since the cast minus held); light and sparks live on the wall
         * clock (story age + held), so they keep moving and fading while the story waits.
         */
        int waitMax, held;
        boolean holding, released, commandSent;
        // the caster's own view when it all began (to cut away from and back to)
        Vec3 startEye, startLook;
        float startFov = 70f;

        G(UUID caster, int casterId, int start, long seed, double ox, double oy, double oz, float fx, float fz, boolean local) {
            this.caster = caster; this.casterId = casterId; this.start = start; this.seed = seed;
            this.ox = ox; this.oy = oy; this.oz = oz; this.fx = fx; this.fz = fz; this.local = local;
        }
    }

    private static final Map<UUID, G> GATES = new HashMap<>();
    private static G localGate;
    private static CameraType savedCamera;
    private static PostChain film;
    private static boolean filmBroken;
    private static int filmW, filmH;

    public static boolean active() { return !GATES.isEmpty(); }

    /** Ticks into the Gate's story (it stands still while the Gate waits for its caster). */
    static float story(G g, float pt) {
        if (g.holding) return Gate.WAIT_AT;
        return ClientState.tick - g.start - g.held + pt;
    }

    /** Ticks since the cast, never stopping (light, sparks, spins). */
    static float wall(G g, float pt) { return ClientState.tick - g.start + pt; }

    /** While it waits, the gates still to open open anyway: by the time the swords fly, every gate is open. */
    static float openAge(G g, float age) { return age + Math.min(g.held, OPEN_TO + 20 - Gate.WAIT_AT); }

    public static boolean localActive() { return localGate != null; }

    private static int q() { return Mth.clamp(Fx.q, 0, 2); }

    private static int capFlying() { return q() == 2 ? 2600 : q() == 1 ? 1400 : 600; }
    private static int capSwirl() { return q() == 2 ? 1400 : q() == 1 ? 700 : 300; }
    private static int capStuck() { return q() == 2 ? 520 : q() == 1 ? 260 : 120; }
    private static int capBits() { return q() == 2 ? 3200 : q() == 1 ? 1600 : 600; }
    private static int portalCount() { return q() == 2 ? 700 : q() == 1 ? 460 : 240; }

    // ---------------------------------------------------------------- packets

    public static void onStart(Packets.GateStart m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (mc.player.position().distanceToSqr(m.x, m.y, m.z) > 320.0 * 320.0) return;
        G old = GATES.remove(m.caster);
        if (old != null && old == localGate) endLocal(old);
        // a sword still standing in its crater from the last Gate stays until it has burned away
        if (old != null && old.finaleHit && ClientState.tick - old.start - old.held < SWORD_GONE) GATES.put(UUID.randomUUID(), old);
        boolean local = mc.player.getUUID().equals(m.caster);
        float yaw = (float) Math.toRadians(m.yaw);
        G g = new G(m.caster, m.casterId, ClientState.tick, m.seed, m.x, m.y, m.z, -Mth.sin(yaw), Mth.cos(yaw), local);
        g.targetId = m.targetId;
        g.tx = g.ptx = m.ax; g.ty = g.pty = m.ay; g.tz = g.ptz = m.az;
        g.targetTick = ClientState.tick;
        g.waitMax = m.waitTicks;
        buildPortals(g);
        GATES.put(m.caster, g);
        play(SoundEvents.BELL_RESONATE, m.x, m.y + 2, m.z, 1.6f, 0.6f);
        play(SoundEvents.BEACON_ACTIVATE, m.x, m.y + 2, m.z, 1.2f, 1.4f);
        if (local) beginLocal(g, mc);
    }

    public static void onTarget(Packets.GateTarget m) {
        G g = GATES.get(m.caster);
        if (g == null) return;
        Vec3 now = targetNow(g, 0f);
        g.ptx = now.x; g.pty = now.y; g.ptz = now.z;
        g.tx = m.x; g.ty = m.y; g.tz = m.z;
        g.targetId = m.targetId;
        g.targetTick = ClientState.tick;
    }

    public static void onFinale(Packets.GateFinale m) {
        G g = GATES.get(m.caster);
        if (g == null) return;
        markFinale(g, m.x, m.y, m.z, m.radius, m.depth);
    }

    /** The last sword's spot is fixed (the server's word beats the client's own guess). */
    private static void markFinale(G g, double x, double y, double z, int r, int d) {
        boolean was = g.finaleSet;
        g.ax = g.pax = x; g.ay = g.pay = y; g.az = g.paz = z;
        g.craterR = r; g.craterD = d;
        g.finaleSet = true;
        if (!was) {
            play(SoundEvents.END_PORTAL_SPAWN, x, y + 40.0D, z, 2.0f, 0.6f);
            play(SoundEvents.BELL_RESONATE, x, y + 40.0D, z, 2.0f, 0.45f);
        }
    }

    /** The waiting Gate was unleashed. */
    public static void onGo(UUID caster) {
        G g = GATES.get(caster);
        if (g == null) return;
        g.released = true;
        if (g.holding) {
            g.holding = false;
            g.flash = Math.max(g.flash, g.local ? 0.5f : 0f);
            g.shake = Math.max(g.shake, g.local ? 1.2f : 0f);
            Vec3 c = casterEye(g, 1f);
            play(SoundEvents.TRIDENT_THUNDER, c.x, c.y, c.z, 1.4f, 0.8f);
        }
    }

    /** Right-click or Alt from the caster while their Gate waits. Returns true if it was taken. */
    public static boolean command() {
        G g = localGate;
        if (g == null) return false;
        if (g.holding && !g.commandSent) {
            g.commandSent = true;
            TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.GateCommand());
        }
        return true;
    }

    public static void onEnd(UUID caster) {
        G g = GATES.get(caster);
        if (g == null || g.end >= 0) return;
        g.end = ClientState.tick;
        if (g == localGate) endLocal(g);
    }

    public static void clear() {
        if (localGate != null) endLocal(localGate);
        GATES.clear();
    }

    // ---------------------------------------------------------------- the sky of gates

    private static void buildPortals(G g) {
        Random r = new Random(g.seed);
        double hx = g.ox, hy = g.oy + RISE + 1.6D, hz = g.oz;
        double rx = -g.fz, rz = g.fx;
        // the first gate: right behind the caster's head
        g.portals.add(new Portal(hx - g.fx * 2.6D, hy + 1.6D, hz - g.fz * 2.6D, 2.1f, 52, 0.6f, r.nextInt(16), 5, true));
        int n = portalCount();
        double clearCos = Math.cos(Math.toRadians(38.0D));
        for (int i = 1; i < n; i++) {
            // all the way round: gates in every direction, only the low sector between the caster and the opponent stays clear
            double ang, elev;
            do {
                ang = r.nextDouble() * Math.PI * 2.0D;
                elev = Math.toRadians(-12.0D + r.nextDouble() * 80.0D);
            } while (Math.cos(ang) > clearCos && elev < Math.toRadians(30.0D));
            boolean big = r.nextFloat() < 0.05f;
            double dist = 9.0D + Math.pow(r.nextDouble(), 0.7D) * 34.0D;
            if (big) dist = Math.max(dist, 16.0D);
            double bx = g.fx * Math.cos(ang) + rx * Math.sin(ang), bz = g.fz * Math.cos(ang) + rz * Math.sin(ang);
            double ce = Math.cos(elev), se = Math.sin(elev);
            float size = big ? 3.0f + r.nextFloat() * 1.6f : 0.7f + (float) Math.pow(r.nextDouble(), 2.0D) * 1.5f;
            // they open in waves: behind the caster first, sweeping round to the front
            double behind = (Math.PI - Math.abs(Math.PI - ang)) / Math.PI; // 0 = ahead .. 1 = behind
            int open = OPEN_FROM + (int) ((dist / 43.0D) * 0.45D * (OPEN_TO - OPEN_FROM)
                    + (1.0D - behind) * 0.55D * (OPEN_TO - OPEN_FROM)) + r.nextInt(10);
            g.portals.add(new Portal(hx + bx * ce * dist, hy + 2.0D + se * dist, hz + bz * ce * dist, size,
                    Math.min(open, OPEN_TO + 20), 0.6f + r.nextFloat() * 0.8f, r.nextInt(16), r.nextInt(8), big));
        }
        buildWall(g, r, hx, hy, hz);
        buildRings(g, r);
    }

    /** A wall of swords hanging in the sky behind the caster, all pointing at the opponent, and a ceiling of cloud. */
    private static void buildWall(G g, Random r, double hx, double hy, double hz) {
        int n = q() == 2 ? 760 : q() == 1 ? 460 : 220;
        double[][] cells = GateWall.grid(n);
        g.wall = new float[n * 4];
        for (int i = 0; i < n; i++) {
            Vec3 w = GateWall.point(g.ox, g.oy + RISE, g.oz, g.fx, g.fz, cells[i][0], cells[i][1]);
            g.wall[i * 4] = (float) w.x; g.wall[i * 4 + 1] = (float) w.y; g.wall[i * 4 + 2] = (float) w.z;
            g.wall[i * 4 + 3] = (float) cells[i][2];
        }
        int nc = q() == 2 ? 70 : q() == 1 ? 44 : 26;
        g.cloud = new float[nc * 3];
        for (int k = 0; k < nc; k++) {
            double a = r.nextDouble() * Math.PI * 2.0D, d = Math.sqrt(r.nextDouble()) * 95.0D;
            g.cloud[k * 3] = (float) (hx + Math.cos(a) * d);
            g.cloud[k * 3 + 1] = (float) (r.nextFloat() * 10f);
            g.cloud[k * 3 + 2] = (float) (hz + Math.sin(a) * d);
        }
    }

    /** Rings of swords turning round the caster, each in its own tilted plane. */
    private static void buildRings(G g, Random r) {
        int nr = q() == 2 ? 28 : q() == 1 ? 18 : 10, per = q() == 2 ? 200 : q() == 1 ? 150 : 90;
        g.ringR = new float[nr]; g.ringW = new float[nr]; g.ringPh = new float[nr]; g.ringAx = new float[nr * 6];
        g.ringN = new int[nr];
        float top = 3.5f + 1.05f * nr;
        for (int i = 0; i < nr; i++) {
            float rad = 3.5f + 1.05f * i + r.nextFloat() * 0.4f;
            g.ringR[i] = rad;
            g.ringW[i] = (0.5f + r.nextFloat() * 0.5f) * (r.nextBoolean() ? 1f : -1f) / Mth.sqrt(rad / 4f) * 0.05f;
            g.ringPh[i] = r.nextFloat() * 6.2832f;
            g.ringN[i] = Math.max(16, (int) (per * rad / top));
            double tilt = r.nextDouble() * Math.PI, roll = r.nextDouble() * Math.PI * 2.0D;
            double nx = Math.sin(tilt) * Math.cos(roll), ny = Math.cos(tilt), nz = Math.sin(tilt) * Math.sin(roll);
            double ux = ny * 0.0D - nz * 1.0D, uy = nz * 0.0D - nx * 0.0D, uz = nx * 1.0D - ny * 0.0D; // n x (0,0,1)... fixed up below
            ux = nz; uy = 0.0D; uz = -nx; // n x (0,1,0)
            double ul = Math.sqrt(ux * ux + uz * uz);
            if (ul < 1.0E-4D) { ux = 1.0D; uz = 0.0D; ul = 1.0D; }
            ux /= ul; uz /= ul;
            double vx = ny * uz - nz * uy, vy = nz * ux - nx * uz, vz = nx * uy - ny * ux;
            g.ringAx[i * 6] = (float) ux; g.ringAx[i * 6 + 1] = (float) uy; g.ringAx[i * 6 + 2] = (float) uz;
            g.ringAx[i * 6 + 3] = (float) vx; g.ringAx[i * 6 + 4] = (float) vy; g.ringAx[i * 6 + 5] = (float) vz;
        }
    }

    // ---------------------------------------------------------------- where things are

    private static Vec3 targetNow(G g, float pt) {
        Minecraft mc = Minecraft.getInstance();
        Entity te = g.targetId >= 0 && mc.level != null ? mc.level.getEntity(g.targetId) : null;
        if (te != null && te.isAlive()) {
            Vec3 p = te.getPosition(pt);
            return new Vec3(p.x, p.y + te.getBbHeight() * 0.55D, p.z);
        }
        float k = Fx.clamp01((ClientState.tick - g.targetTick + pt) / 5f);
        return new Vec3(Mth.lerp(k, g.ptx, g.tx), Mth.lerp(k, g.pty, g.ty), Mth.lerp(k, g.ptz, g.tz));
    }

    private static Vec3 casterEye(G g, float pt) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(g.casterId);
        if (e != null) return e.getPosition(pt).add(0.0D, 1.55D, 0.0D);
        return new Vec3(g.ox, g.oy + RISE + 1.55D, g.oz);
    }

    private static double groundAt(double x, double z, double fallback) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return fallback;
        int h = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
        return h > mc.level.getMinBuildHeight() + 1 ? h : fallback;
    }

    // ---------------------------------------------------------------- sound

    private static void play(SoundEvent e, double x, double y, double z, float vol, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        mc.getSoundManager().play(new SimpleSoundInstance(e, SoundSource.PLAYERS, vol, pitch, mc.level.random, x, y, z));
    }

    // ---------------------------------------------------------------- the simulation (20 times a second)

    public static void tick(Minecraft mc) {
        tickAlt(mc);
        if (GATES.isEmpty() || mc.level == null) return;
        long t0 = System.nanoTime();
        try {
            tickGates(mc);
        } finally {
            com.trueoneabove.Perf.CLIENT_TICK.add(com.trueoneabove.Perf.C_GATE, t0);
        }
    }

    private static void tickGates(Minecraft mc) {
        int now = ClientState.tick;
        RandomSource rnd = mc.level.random;
        Iterator<G> it = GATES.values().iterator();
        while (it.hasNext()) {
            G g = it.next();
            if (g.holding) {
                g.held++;
                // never stuck: if the word from the server never comes, it goes on its own
                if (g.held > g.waitMax + 60) { g.holding = false; g.released = true; }
            }
            int age = now - g.start - g.held;
            if (!g.holding && !g.released && g.waitMax > 0 && age > Gate.WAIT_AT) {
                g.holding = true;
                g.held += age - Gate.WAIT_AT;
                age = Gate.WAIT_AT;
            }
            if (g.end >= 0) g.holding = false;
            // the last sword outlives the Gate: it stands in its crater, then burns away
            boolean linger = g.finaleHit && age < SWORD_GONE + Gate.FLANK_2 + 6;
            if (!linger && (age > DURATION + 50 || (g.end >= 0 && now - g.end > 50))) {
                if (g == localGate) endLocal(g);
                it.remove();
                continue;
            }
            if (g == localGate && (age >= DURATION || g.end >= 0)) endLocal(g);
            simulate(g, age, rnd);
            if (g == localGate) controlLocal(g, age, mc);
        }
    }

    private static void add(G g, Bit b) {
        b.born += g.held;
        if (g.bits.size() < capBits()) g.bits.add(b);
    }

    private static void simulate(G g, int age, RandomSource rnd) {
        g.shake *= 0.86f;
        g.flash *= 0.78f;
        g.ink *= 0.45f;
        if (g.local) for (int c : CUTS) if (age == c) g.flash = Math.max(g.flash, 0.3f);
        boolean open = g.end < 0;
        Vec3 tgt = targetNow(g, 1f);
        double groundT = groundAt(tgt.x, tgt.z, tgt.y - 1.0D);
        boolean grounded = tgt.y - groundT < 3.0D;

        // gates opening (each one rings)
        int chimes = 0;
        for (Portal p : g.portals) {
            if (p.opened || openAge(g, age) < p.open || !open) continue;
            p.opened = true;
            if (chimes++ < 2) play(p.big ? SoundEvents.BELL_RESONATE : SoundEvents.AMETHYST_BLOCK_CHIME, p.x, p.y, p.z,
                    p.big ? 1.2f : 0.7f, p.big ? 1.3f : 0.6f + rnd.nextFloat() * 0.8f);
        }

        // the barrage
        if (open && age >= FIRE_START && age < FINALE) {
            float rate = age >= ALL_AT_ONCE ? 0.45f : 0.05f + 0.10f * Fx.smooth((age - FIRE_START) / 140f);
            if (age == ALL_AT_ONCE) for (Portal p : g.portals) p.acc += 1f;
            int cap = capFlying(), throwsHeard = 0;
            for (Portal p : g.portals) {
                if (!p.opened || openAge(g, age) < p.open + 10) continue;
                p.acc += rate * p.rate;
                while (p.acc >= 1f) {
                    p.acc -= 1f;
                    if (g.flying.size() >= cap) continue;
                    launch(g, p, age, rnd, tgt, grounded, groundT);
                    if ((age & 1) == 0 && throwsHeard++ < 2) play(SoundEvents.TRIDENT_THROW, p.x, p.y, p.z, 0.45f, 1.2f + rnd.nextFloat() * 0.7f);
                }
            }
        }

        // weapons landing (compacted in place: removing from the middle of a big list one by one is quadratic)
        int hitsHeard = 0, keep = 0;
        List<Sword> fl = g.flying;
        for (int i = 0, n = fl.size(); i < n; i++) {
            Sword s = fl.get(i);
            if (age < s.launch + s.dist / s.speed) { fl.set(keep++, s); continue; }
            impact(g, s, age, rnd, hitsHeard++ < 2);
        }
        if (keep < fl.size()) fl.subList(keep, fl.size()).clear();

        // blades in the ground glow, then fade into motes of light
        while (!g.stuck.isEmpty()) {
            Stuck s = g.stuck.peekFirst();
            if (g.stuck.size() <= capStuck() && age + g.held - s.born <= s.life) break;
            g.stuck.pollFirst();
            for (int i = 0; i < 3; i++) {
                float f = rnd.nextFloat() * 2.4f * s.size;
                add(g, new Bit(EMBER, s.x - s.dx * f, s.y - s.dy * f, s.z - s.dz * f,
                        (rnd.nextFloat() - 0.5f) * 0.03f, 0.03f + rnd.nextFloat() * 0.04f, (rnd.nextFloat() - 0.5f) * 0.03f,
                        0.35f, age, 20 + rnd.nextInt(20), 0f));
            }
        }

        // light and sparks (compacted in place, like the weapons)
        List<Bit> bl = g.bits;
        int live = 0;
        for (int i = 0, n = bl.size(); i < n; i++) {
            Bit b = bl.get(i);
            if (age + g.held - b.born > b.life) continue;
            bl.set(live++, b);
            b.x += b.vx; b.y += b.vy; b.z += b.vz;
            switch (b.kind) {
                case SPARK -> { b.vx *= 0.93f; b.vz *= 0.93f; b.vy = b.vy * 0.95f - 0.045f; }
                case SMOKE -> { b.vx *= 0.95f; b.vz *= 0.95f; b.vy = b.vy * 0.95f + 0.004f; }
                case EMBER -> { b.vx *= 0.97f; b.vz *= 0.97f; b.vy = b.vy * 0.97f + 0.006f; }
                default -> { }
            }
        }
        if (live < bl.size()) bl.subList(live, bl.size()).clear();

        // golden motes rising around the caster
        if (open && age < CLOSE_FROM) {
            Vec3 c = casterEye(g, 1f);
            int n = q() == 0 ? 1 : 2;
            for (int i = 0; i < n; i++) {
                double a = rnd.nextDouble() * Math.PI * 2.0D, rr = 0.6D + rnd.nextDouble() * 1.4D;
                add(g, new Bit(EMBER, c.x + Math.cos(a) * rr, c.y - 1.6D + rnd.nextDouble() * 2.0D, c.z + Math.sin(a) * rr,
                        0f, 0.03f + rnd.nextFloat() * 0.03f, 0f, 0.28f, age, 30 + rnd.nextInt(20), 0f));
            }
        }

        // the finale: the swords gather and swirl into one sword the size of a tower
        if (!g.finaleSet && age >= SWIRL_FROM - 2) {
            markFinale(g, tgt.x, grounded ? groundT : tgt.y - 1.0D, tgt.z, 0, 0);
        }
        if (age == SWIRL_FROM && g.wall.length > 0) {
            for (int i = 0; i + 3 < g.wall.length && g.swirl.size() < capSwirl() + g.wall.length / 4; i += 4) {
                g.swirl.add(new Swirl(g.wall[i], g.wall[i + 1], g.wall[i + 2], age, 26 + rnd.nextInt(14),
                        (rnd.nextBoolean() ? 1f : -1f) * (2.5f + rnd.nextFloat() * 3f), 4f + rnd.nextFloat() * 10f,
                        rnd.nextFloat() * GateGiant.L * 0.96f, 2.2f, rnd.nextInt(8)));
            }
        }
        if (g.finaleSet && age >= SWIRL_FROM && age < DROP_FROM - 30 && !g.portals.isEmpty() && g.swirl.size() < capSwirl()) {
            int per = capSwirl() / (DROP_FROM - 30 - SWIRL_FROM) + 1;
            for (int i = 0; i < per; i++) {
                Portal p = g.portals.get(rnd.nextInt(g.portals.size()));
                if (!p.opened) continue;
                g.swirl.add(new Swirl(p.x, p.y, p.z, age, 22 + rnd.nextInt(14), (rnd.nextBoolean() ? 1f : -1f) * (2.5f + rnd.nextFloat() * 3f),
                        4f + rnd.nextFloat() * 10f, rnd.nextFloat() * GateGiant.L * 0.96f, 1.1f + rnd.nextFloat() * 1.3f, rnd.nextInt(8)));
            }
        }
        if (!g.swirl.isEmpty()) {
            int keepS = 0;
            List<Swirl> sl = g.swirl;
            for (int i = 0, n = sl.size(); i < n; i++) {
                Swirl w = sl.get(i);
                if (age < w.born + w.dur) { sl.set(keepS++, w); continue; }
                if (rnd.nextInt(6) == 0) add(g, new Bit(FLASH, g.ax, GateGiant.tipY(g, age) + w.hgt, g.az, 0f, 0f, 0f, 2.2f, age, 5, 0f));
            }
            if (keepS < sl.size()) sl.subList(keepS, sl.size()).clear();
        }
        if (!g.finaleHit && age >= FINALE_HIT && g.finaleSet) {
            g.finaleHit = true;
            megaImpact(g, age, rnd);
        }
        // the two flanking swords: they fall a little after the first
        if (g.finaleSet && age >= DROP_FROM - 10) {
            for (int k = 0; k < 2; k++) {
                int delay = k == 0 ? Gate.FLANK_1 : Gate.FLANK_2;
                if (g.flank[k] == null) {
                    double[] p = Gate.flankPoint(new Vec3(g.ox, g.oy, g.oz), new Vec3(g.ax, g.ay, g.az), k + 1);
                    G f = new G(g.caster, g.casterId, g.start, g.seed, g.ox, g.oy, g.oz, g.fx, g.fz, false);
                    f.held = g.held;
                    f.released = true;
                    f.ax = f.pax = p[0]; f.az = f.paz = p[1];
                    f.ay = f.pay = groundAt(p[0], p[1], g.ay);
                    f.craterR = g.craterR > 0 ? Math.round(g.craterR * (float) com.trueoneabove.Crater.FLANK / com.trueoneabove.Crater.BIG) : 0;
                    f.craterD = f.craterR > 0 ? com.trueoneabove.Crater.depthFor(f.craterR) : 0;
                    f.finaleSet = true;
                    g.flank[k] = f;
                }
                G f = g.flank[k];
                if (!f.finaleHit && age >= FINALE_HIT + delay) {
                    f.finaleHit = true;
                    impactAt(g, f.ax, f.ay, f.az, f.craterR > 0 ? f.craterR : 8f, age, rnd, 0.6f);
                }
            }
        }
        // the sword burning away from the pommel down, into embers
        if (g.finaleHit && age >= DISSOLVE_FROM && age <= SWORD_GONE) {
            float top = GateGiant.top(g, age);
            double tipNow = GateGiant.tipY(g, age);
            float hw = GateGiant.halfWidth(top) + 0.5f;
            int n = q() == 0 ? 3 : 7;
            for (int i = 0; i < n; i++) {
                double y = tipNow + top + (rnd.nextDouble() - 0.5D) * 1.5D;
                add(g, new Bit(i % 3 == 0 ? SPARK : EMBER, g.ax + (rnd.nextDouble() - 0.5D) * hw * 2.0D, y, g.az + (rnd.nextDouble() - 0.5D) * 3.0D,
                        (rnd.nextFloat() - 0.5f) * 0.06f, 0.05f + rnd.nextFloat() * 0.1f, (rnd.nextFloat() - 0.5f) * 0.06f,
                        i % 3 == 0 ? 0.9f : 0.7f, age, 30 + rnd.nextInt(30), 0f));
            }
        }
        if (g.finaleHit && age > FINALE_HIT && age < DISSOLVE_FROM && (age & 3) == 0 && g.craterR > 0) {
            double a = rnd.nextDouble() * Math.PI * 2.0D, d = rnd.nextDouble() * g.craterR;
            add(g, new Bit(EMBER, g.ax + Math.cos(a) * d, g.ay - g.craterD * (1.0D - d * d / (g.craterR * (double) g.craterR)) + 0.5D,
                    g.az + Math.sin(a) * d, 0f, 0.04f + rnd.nextFloat() * 0.06f, 0f, 0.6f, age, 30 + rnd.nextInt(25), 0f));
        }
        if (age == ALL_AT_ONCE) {
            Vec3 c = casterEye(g, 1f);
            play(SoundEvents.BELL_RESONATE, c.x, c.y, c.z, 2.0f, 0.5f);
            play(SoundEvents.WARDEN_SONIC_BOOM, c.x, c.y, c.z, 0.7f, 1.6f);
        }
        if (age == RISE_FROM) {
            play(SoundEvents.BEACON_POWER_SELECT, g.ox, g.oy + 1, g.oz, 1.4f, 0.7f);
            add(g, new Bit(GROUND_RING, g.ox, g.oy + 0.1D, g.oz, 0f, 0f, 0f, 7f, age, 22, 0f));
        }
        if (age == CLOSE_FROM) {
            Vec3 c = casterEye(g, 1f);
            play(SoundEvents.BEACON_DEACTIVATE, c.x, c.y, c.z, 1.6f, 1.4f);
        }
    }

    private static void launch(G g, Portal p, int age, RandomSource rnd, Vec3 tgt, boolean grounded, double groundT) {
        Sword s = new Sword();
        s.sx = p.x; s.sy = p.y; s.sz = p.z;
        double spread = 0.3D + 2.6D * Math.pow(rnd.nextDouble(), 0.8D), a = rnd.nextDouble() * Math.PI * 2.0D;
        double ex = tgt.x + Math.cos(a) * spread, ez = tgt.z + Math.sin(a) * spread, ey;
        s.ground = grounded && rnd.nextFloat() < 0.65f;
        if (s.ground) ey = groundAt(ex, ez, groundT) + 0.05D;
        else ey = tgt.y + (rnd.nextDouble() - 0.5D) * 1.2D;
        double dx = ex - s.sx, dy = ey - s.sy, dz = ez - s.sz;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d < 1.0D) return;
        s.dx = (float) (dx / d); s.dy = (float) (dy / d); s.dz = (float) (dz / d);
        s.dist = (float) d;
        s.speed = 2.4f + rnd.nextFloat() * 1.8f;
        // it leaves from where the loaded blade stood, and the gate loads another
        s.launch = age;
        s.size = p.bladeSize;
        s.variant = p.variant;
        p.lastFire = age;
        p.bladeSize = (p.big ? 1.6f : 0.75f) + rnd.nextFloat() * 0.5f;
        p.variant = rnd.nextInt(8);
        g.flying.add(s);
    }

    private static void impact(G g, Sword s, int age, RandomSource rnd, boolean heard) {
        double ex = s.sx + s.dx * s.dist, ey = s.sy + s.dy * s.dist, ez = s.sz + s.dz * s.dist;
        add(g, new Bit(FLASH, ex, ey, ez, 0f, 0f, 0f, 1.4f * s.size, age, 5, 0f));
        if (rnd.nextFloat() < 0.5f) add(g, new Bit(RING, ex, ey, ez, 0f, 0f, 0f, 3.2f * s.size, age, 9, 0f));
        if (s.ground) {
            int dust = rnd.nextFloat() < 0.6f ? 2 : 1;
            for (int i = 0; i < dust; i++) {
                add(g, new Bit(SMOKE, ex, ey + 0.3D, ez, (rnd.nextFloat() - 0.5f) * 0.08f, 0.02f + rnd.nextFloat() * 0.02f,
                        (rnd.nextFloat() - 0.5f) * 0.08f, 1.3f + rnd.nextFloat() * 1.2f, age, 26 + rnd.nextInt(24),
                        (rnd.nextFloat() - 0.5f) * 0.2f));
            }
        }
        int sparks = 3 + rnd.nextInt(3);
        for (int i = 0; i < sparks; i++) {
            double a = rnd.nextDouble() * Math.PI * 2.0D;
            float up = 0.2f + rnd.nextFloat() * 0.5f, out = 0.15f + rnd.nextFloat() * 0.35f;
            add(g, new Bit(SPARK, ex, ey + 0.1D, ez, (float) Math.cos(a) * out, up, (float) Math.sin(a) * out,
                    0.5f + rnd.nextFloat() * 0.4f, age, 8 + rnd.nextInt(8), 0f));
        }
        if (s.ground) {
            float l = 2.6f * s.size;
            g.stuck.addLast(new Stuck(ex, ey, ez, s.dx, s.dy, s.dz, s.size, s.variant, age + g.held, 70 + rnd.nextInt(50)));
            if (l > 0f && heard) play(SoundEvents.TRIDENT_HIT_GROUND, ex, ey, ez, 0.8f, 0.7f + rnd.nextFloat() * 0.6f);
        } else if (heard) {
            play(SoundEvents.TRIDENT_HIT, ex, ey, ez, 0.8f, 0.7f + rnd.nextFloat() * 0.6f);
        }
        if (g.local) g.shake = Math.min(1.4f, g.shake + 0.03f);
    }

    private static void megaImpact(G g, int age, RandomSource rnd) {
        impactAt(g, g.ax, g.ay, g.az, g.craterR > 0 ? g.craterR : 9f, age, rnd, 1f);
    }

    /** A strike of one of the giant swords at (px, py, pz); sc scales the flash (the flanking swords are smaller). */
    private static void impactAt(G g, double px, double py, double pz, float crater, int age, RandomSource rnd, float sc) {
        double x = px, y = py + 0.2D, z = pz;
        // the light and rings stay a sensible size however big the crater is
        float cr = Math.min(crater, 16f);
        add(g, new Bit(FLASH, x, y + 3.0D, z, 0f, 0f, 0f, 60f * sc, age, 18, 0f));
        add(g, new Bit(RING, x, y + 3.0D, z, 0f, 0f, 0f, 40f * sc, age, 20, 0f));
        add(g, new Bit(GROUND_RING, x, y, z, 0f, 0f, 0f, cr * 3.6f, age, 34, 0f));
        add(g, new Bit(GROUND_RING, x, y + 0.1D, z, 0f, 0f, 0f, cr * 2.0f, age, 24, 0f));
        add(g, new Bit(GROUND_RING, x, y + 0.2D, z, 0f, 0f, 0f, cr * 1.1f, age, 16, 0f));
        int puffs = q() == 0 ? 18 : 42;
        for (int i = 0; i < puffs; i++) {
            double a = i * Math.PI * 2.0D / puffs + rnd.nextDouble() * 0.2D;
            float sp = 0.45f + rnd.nextFloat() * 0.5f;
            add(g, new Bit(SMOKE, x + Math.cos(a) * 2.0D, y + 0.6D, z + Math.sin(a) * 2.0D,
                    (float) Math.cos(a) * sp, 0.03f + rnd.nextFloat() * 0.05f, (float) Math.sin(a) * sp,
                    4.0f + rnd.nextFloat() * 3.5f, age, 60 + rnd.nextInt(40), (rnd.nextFloat() - 0.5f) * 0.1f));
        }
        int sparks = q() == 0 ? 40 : 110;
        for (int i = 0; i < sparks; i++) {
            double a = rnd.nextDouble() * Math.PI * 2.0D;
            float up = 0.5f + rnd.nextFloat() * 1.3f, out = 0.5f + rnd.nextFloat() * 1.2f;
            add(g, new Bit(SPARK, x, y + 1.0D, z, (float) Math.cos(a) * out, up, (float) Math.sin(a) * out,
                    1.2f + rnd.nextFloat() * 1.2f, age, 16 + rnd.nextInt(16), 0f));
        }
        for (int i = 0; i < 50; i++) {
            add(g, new Bit(EMBER, x + (rnd.nextDouble() - 0.5D) * 12.0D, y + rnd.nextDouble() * 6.0D, z + (rnd.nextDouble() - 0.5D) * 12.0D,
                    (rnd.nextFloat() - 0.5f) * 0.1f, 0.05f + rnd.nextFloat() * 0.1f, (rnd.nextFloat() - 0.5f) * 0.1f,
                    0.6f, age, 40 + rnd.nextInt(40), 0f));
        }
        // blades stuck in the ground where the crater opens are blown away
        double rr = (crater + 2.0D) * (crater + 2.0D);
        g.stuck.removeIf(st -> (st.x - x) * (st.x - x) + (st.z - z) * (st.z - z) < rr);
        play(SoundEvents.GENERIC_EXPLODE, x, y, z, 3.0f, 0.6f);
        play(SoundEvents.LIGHTNING_BOLT_THUNDER, x, y, z, 2.5f, 0.8f);
        play(SoundEvents.WARDEN_SONIC_BOOM, x, y, z, 2.0f, 0.6f);
        if (g.local) { g.flash = Math.max(g.flash, sc); g.shake = Math.max(g.shake, 2.8f * sc); if (sc >= 1f) g.ink = 1f; }
    }

    // ---------------------------------------------------------------- the caster: rise, hover, face the opponent

    private static void beginLocal(G g, Minecraft mc) {
        localGate = g;
        LocalPlayer p = mc.player;
        g.startEye = p.getEyePosition();
        g.startLook = p.getLookAngle();
        g.startFov = mc.options.fov().get().floatValue();
        if (TOAConfig.GATE_CAMERA.get()) {
            savedCamera = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        openFilm(mc);
    }

    private static void endLocal(G g) {
        if (localGate != g) return;
        localGate = null;
        Minecraft mc = Minecraft.getInstance();
        if (savedCamera != null) {
            mc.options.setCameraType(savedCamera);
            savedCamera = null;
        }
        if (mc.player != null) mc.player.setNoGravity(false);
        closeFilm();
    }

    private static void controlLocal(G g, int age, Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        double rise = RISE * Fx.smoother(Fx.clamp01((age - RISE_FROM) / (float) (RISE_TO - RISE_FROM)));
        double bob = age > RISE_TO ? Math.sin((age - RISE_TO) * 0.07D) * 0.25D : 0.0D;
        double dx = Mth.clamp(g.ox - p.getX(), -1.2D, 1.2D), dy = Mth.clamp(g.oy + rise + bob - p.getY(), -1.2D, 1.2D),
                dz = Mth.clamp(g.oz - p.getZ(), -1.2D, 1.2D);
        p.setNoGravity(true);
        p.fallDistance = 0.0F;
        p.setDeltaMovement(dx, dy, dz);
        // while the Gate waits, the caster looks around and picks what to unleash it on
        if (!g.holding) face(p, g, 1f);
    }

    /** Turns the caster to face the opponent (body, head and view). */
    private static void face(Player p, G g, float pt) {
        Vec3 eye = p.getEyePosition(pt), t = targetNow(g, pt);
        double dx = t.x - eye.x, dy = t.y - eye.y, dz = t.z - eye.z;
        double h = Math.sqrt(dx * dx + dz * dz);
        if (h < 1.0E-3D && Math.abs(dy) < 1.0E-3D) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(-Math.atan2(dy, h));
        p.setYRot(yaw); p.yRotO = yaw;
        p.setXRot(pitch); p.xRotO = pitch;
        p.setYHeadRot(yaw); p.yHeadRotO = yaw;
        p.yBodyRot = yaw; p.yBodyRotO = yaw;
    }

    /** How far into its pose a player opening a Gate is (0..1), for the TheTrueOneAbove pose. */
    public static float pose(Player p, float pt) {
        for (G g : GATES.values()) {
            if (g.casterId != p.getId()) continue;
            float age = story(g, pt);
            float out = g.end >= 0 ? Fx.smooth((ClientState.tick - g.end + pt) / 10f) : Fx.smooth((age - (DURATION - 12f)) / 12f);
            return Fx.spring((age - 16f) / 20f) * (1f - out);
        }
        return 0f;
    }

    // ---------------------------------------------------------------- triple Alt

    private static int altCount;
    private static long altFirst, altLast;
    private static boolean menuPending;

    /**
     * Alt was pressed. In Atlas armor, three presses in a second open the Gate; a single press still opens the mod
     * menu, a moment later (to see whether more presses come). Returns true to open the menu right away.
     */
    public static boolean onAlt(Minecraft mc) {
        if (localGate != null) { command(); return false; }
        if (mc.player == null || Armor.atlasPieces(mc.player) <= 0) return true;
        long now = Util.getMillis();
        if (now - altFirst > 1000L) { altFirst = now; altCount = 0; }
        altCount++;
        altLast = now;
        if (altCount >= 3) {
            altCount = 0;
            altFirst = 0L;
            menuPending = false;
            TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.GateCast());
        } else {
            menuPending = true;
        }
        return false;
    }

    private static void tickAlt(Minecraft mc) {
        if (!menuPending || Util.getMillis() - altLast < 420L) return;
        menuPending = false;
        altCount = 0;
        if (mc.screen == null && mc.player != null && localGate == null) mc.setScreen(new ModMenuScreen());
    }

    // ---------------------------------------------------------------- drawing

    static float rx, ry, rz, ux, uy, uz, lx, ly, lz;

    /** A quad centred on (cx, cy, cz) spanning ±a and ±b; b points at the top of the sprite. */
    static void quad(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float u0, float v0, float u1, float v1, float r, float g, float b, float a) {
        vc.vertex(m, cx - ax - bx, cy - ay - by, cz - az - bz).color(r, g, b, a).uv(u0, v1).endVertex();
        vc.vertex(m, cx + ax - bx, cy + ay - by, cz + az - bz).color(r, g, b, a).uv(u1, v1).endVertex();
        vc.vertex(m, cx + ax + bx, cy + ay + by, cz + az + bz).color(r, g, b, a).uv(u1, v0).endVertex();
        vc.vertex(m, cx - ax + bx, cy - ay + by, cz - az + bz).color(r, g, b, a).uv(u0, v0).endVertex();
    }

    static void billboard(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz, float s,
                                  float u0, float v0, float u1, float v1, float r, float g, float b, float a) {
        quad(vc, m, cx, cy, cz, rx * s, ry * s, rz * s, ux * s, uy * s, uz * s, u0, v0, u1, v1, r, g, b, a);
    }

    private static void bladeVertex(VertexConsumer vc, Matrix4f m, Matrix3f nm, float x, float y, float z,
                                    float u, float v, float nx, float ny, float nz) {
        vc.vertex(m, x, y, z).color(1f, 1f, 1f, 1f).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(Fx.FULL_BRIGHT).normal(nm, nx, ny, nz).endVertex();
    }

    /** The sword sprite (256 px, tip at the top right) and its glow (the sword at 11/16 size in the middle). */
    static final float SWORD_U0 = 0.5f * T, SWORD_U1 = 255.5f * T, SWORD_V0 = 512.5f * T, SWORD_V1 = 767.5f * T;
    static final float SWORD_GLOW_U0 = 256.5f * T, SWORD_GLOW_U1 = 511.5f * T;
    /** How many swords this frame were drawn as real 3D models (the nearest ones), and how many may be. */
    private static int solidSwords;

    private static int solidCap() { return q() == 2 ? 240 : q() == 1 ? 120 : 48; }

    /**
     * One sword, tip along (dx, dy, dz), centred on (cx, cy, cz) relative to the camera (it sits at the origin here):
     * a light-gold sword like an inventory item, turned so its blade runs from the grip to the tip. Near the camera
     * it is a real model one pixel thick (the faces and every pixel's edge), turning only with its flight; further
     * away it is the flat sprite, always turned to the camera. Then its glow, and a streak of light when it flies.
     */
    private static void weapon(VertexConsumer blade, VertexConsumer add, Matrix4f m, Matrix3f nm,
                               float cx, float cy, float cz, float dx, float dy, float dz, float len, int variant,
                               float glow, float trail) {
        float d2 = cx * cx + cy * cy + cz * cz, near = len * 10f;
        boolean solid = d2 < near * near && solidSwords < solidCap();
        float sx, sy, sz;
        if (solid) {
            // flat across the flight, fixed in the world: d x up
            sx = -dz; sy = 0f; sz = dx;
            solidSwords++;
        } else {
            // across the blade, facing the camera
            sx = dy * -cz - dz * -cy; sy = dz * -cx - dx * -cz; sz = dx * -cy - dy * -cx;
        }
        float sl = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1.0E-4f) { sx = rx; sy = ry; sz = rz; } else { sx /= sl; sy /= sl; sz /= sl; }
        // the sprite's diagonal (grip corner to tip corner) along the blade: right = (d + s) h, up = (d - s) h
        float h = len * 0.25f; // len / (2 sqrt 2), times sqrt 2 for the normalised (d +- s) / sqrt 2
        float ax = (dx + sx) * h, ay = (dy + sy) * h, az = (dz + sz) * h;
        float bx = (dx - sx) * h, by = (dy - sy) * h, bz = (dz - sz) * h;
        // the face's normal: s x d
        float nx = sy * dz - sz * dy, ny = sz * dx - sx * dz, nz = sx * dy - sy * dx;
        if (!solid && nx * -cx + ny * -cy + nz * -cz < 0f) { nx = -nx; ny = -ny; nz = -nz; }
        if (solid) {
            float th = len * 0.0221f; // half a pixel: the sprite's side (len / sqrt 2) / 32
            for (int side = -1; side <= 1; side += 2) {
                float ox = nx * th * side, oy = ny * th * side, oz = nz * th * side;
                spriteFace(blade, m, nm, cx + ox, cy + oy, cz + oz, ax, ay, az, bx, by, bz, nx * side, ny * side, nz * side);
            }
            edges3d(blade, m, nm, cx, cy, cz, ax, ay, az, bx, by, bz, nx, ny, nz, th);
        } else {
            spriteFace(blade, m, nm, cx, cy, cz, ax, ay, az, bx, by, bz, nx, ny, nz);
        }
        if (glow > 0.01f) {
            float gk = 16f / 11f;
            quad(add, m, cx, cy, cz, ax * gk, ay * gk, az * gk, bx * gk, by * gk, bz * gk,
                    SWORD_GLOW_U0, SWORD_V0, SWORD_GLOW_U1, SWORD_V1, 1f, 0.95f, 0.82f, glow);
        }
        if (trail > 0.05f) {
            float w = len * 0.09f;
            float tx = cx - dx * len * 0.45f - dx * trail * 0.5f, ty = cy - dy * len * 0.45f - dy * trail * 0.5f,
                    tz = cz - dz * len * 0.45f - dz * trail * 0.5f;
            // the streak faces the camera whatever the blade does
            float qx = dy * -tz - dz * -ty, qy = dz * -tx - dx * -tz, qz = dx * -ty - dy * -tx;
            float ql = Mth.sqrt(qx * qx + qy * qy + qz * qz);
            if (ql > 1.0E-4f) {
                qx /= ql; qy /= ql; qz /= ql;
                quad(add, m, tx, ty, tz, qx * w, qy * w, qz * w, dx * trail * 0.5f, dy * trail * 0.5f, dz * trail * 0.5f,
                        TRAIL_U0, TRAIL_V0, TRAIL_U1, TRAIL_V1, 1f, 0.95f, 0.8f, 0.75f);
            }
        }
    }

    /** The whole sprite on one face, centred on (cx, cy, cz): a = half its width (to the right), b = half its height. */
    private static void spriteFace(VertexConsumer vc, Matrix4f m, Matrix3f nm, float cx, float cy, float cz,
                                   float ax, float ay, float az, float bx, float by, float bz, float nx, float ny, float nz) {
        bladeVertex(vc, m, nm, cx - ax - bx, cy - ay - by, cz - az - bz, SWORD_U0, SWORD_V1, nx, ny, nz);
        bladeVertex(vc, m, nm, cx + ax - bx, cy + ay - by, cz + az - bz, SWORD_U1, SWORD_V1, nx, ny, nz);
        bladeVertex(vc, m, nm, cx + ax + bx, cy + ay + by, cz + az + bz, SWORD_U1, SWORD_V0, nx, ny, nz);
        bladeVertex(vc, m, nm, cx - ax + bx, cy - ay + by, cz - az + bz, SWORD_U0, SWORD_V0, nx, ny, nz);
    }

    /** The sides of every pixel on the sprite's outline: one pixel deep (2 th), coloured like the pixel. */
    private static void edges3d(VertexConsumer vc, Matrix4f m, Matrix3f nm, float cx, float cy, float cz,
                                float ax, float ay, float az, float bx, float by, float bz, float nx, float ny, float nz, float th) {
        float al = Mth.sqrt(ax * ax + ay * ay + az * az), bl = Mth.sqrt(bx * bx + by * by + bz * bz);
        if (al < 1.0E-5f || bl < 1.0E-5f) return;
        float tx = nx * th, ty = ny * th, tz = nz * th;
        float du = (SWORD_U1 - SWORD_U0) / 16f, dv = (SWORD_V1 - SWORD_V0) / 16f;
        int[] e = GateSword.EDGES;
        for (int i = 0, n = GateSword.EDGE_COUNT; i < n; i++) {
            int px = e[i * 3], py = e[i * 3 + 1], side = e[i * 3 + 2];
            float fx = (px + 0.5f) / 8f - 1f, fy = 1f - (py + 0.5f) / 8f;
            float u = SWORD_U0 + (px + 0.5f) * du, v = SWORD_V0 + (py + 0.5f) * dv;
            float ox, oy, oz, sx, sy, sz, enx, eny, enz;
            if (side <= 1) {
                float sg = side == 0 ? 1f : -1f;
                fx += sg / 16f;
                sx = bx / 16f; sy = by / 16f; sz = bz / 16f;
                enx = ax / al * sg; eny = ay / al * sg; enz = az / al * sg;
            } else {
                float sg = side == 2 ? 1f : -1f;
                fy += sg / 16f;
                sx = ax / 16f; sy = ay / 16f; sz = az / 16f;
                enx = bx / bl * sg; eny = by / bl * sg; enz = bz / bl * sg;
            }
            ox = cx + ax * fx + bx * fy; oy = cy + ay * fx + by * fy; oz = cz + az * fx + bz * fy;
            bladeVertex(vc, m, nm, ox - sx - tx, oy - sy - ty, oz - sz - tz, u, v, enx, eny, enz);
            bladeVertex(vc, m, nm, ox + sx - tx, oy + sy - ty, oz + sz - tz, u, v, enx, eny, enz);
            bladeVertex(vc, m, nm, ox + sx + tx, oy + sy + ty, oz + sz + tz, u, v, enx, eny, enz);
            bladeVertex(vc, m, nm, ox - sx + tx, oy - sy + ty, oz - sz + tz, u, v, enx, eny, enz);
        }
    }

    public static void render(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        if (GATES.isEmpty()) return;
        Vector3f lk = cam.getLookVector(), lf = cam.getLeftVector(), up = cam.getUpVector();
        rx = -lf.x(); ry = -lf.y(); rz = -lf.z();
        ux = up.x(); uy = up.y(); uz = up.z();
        lx = lk.x(); ly = lk.y(); lz = lk.z();
        Vec3 c = cam.getPosition();
        Matrix4f m = ps.last().pose();
        Matrix3f nm = ps.last().normal();
        VertexConsumer add = buf.getBuffer(FxRenderTypes.GATE_ADD);
        VertexConsumer blade = buf.getBuffer(FxRenderTypes.GATE_BLADE);
        VertexConsumer smoke = buf.getBuffer(FxRenderTypes.GATE_SMOKE);
        VertexConsumer solid = buf.getBuffer(FxRenderTypes.CORE);
        solidSwords = 0;
        for (G g : GATES.values()) draw(g, m, nm, add, blade, smoke, solid, c, pt);
    }

    private static void draw(G g, Matrix4f m, Matrix3f nm, VertexConsumer add, VertexConsumer blade, VertexConsumer smoke,
                             VertexConsumer solid, Vec3 c, float pt) {
        float age = story(g, pt), wallAge = wall(g, pt), oAge = openAge(g, age);
        float closing = g.end >= 0 ? Fx.smooth((ClientState.tick - g.end + pt) / 24f) : Fx.smooth((age - CLOSE_FROM) / 16f);
        float alive = 1f - Fx.easeInCubic(closing);
        Vec3 tgt = targetNow(g, pt);

        // 1. the pillar of light the caster rises on
        if (age < 130f) {
            float k = Fx.smooth((age - 10f) / 12f) * (1f - Fx.smooth((age - 92f) / 36f));
            if (k > 0.01f) {
                float bx = (float) (g.ox - c.x), by = (float) (g.oy - c.y), bz = (float) (g.oz - c.z);
                float h = 34f;
                // a vertical beam that always faces you: across = up x (to camera)
                float ax = -bz, az = bx, al = Mth.sqrt(ax * ax + az * az);
                if (al > 1.0E-4f) { ax /= al; az /= al; } else { ax = 1f; az = 0f; }
                float wpx = 1.9f * k;
                quad(add, m, bx, by + h * 0.5f, bz, ax * wpx * 2.4f, 0f, az * wpx * 2.4f, 0f, h * 0.5f, 0f,
                        BEAM_U0, BEAM_V0, BEAM_U1, BEAM_V1, 1f, 0.9f, 0.68f, 0.35f * k);
                quad(add, m, bx, by + h * 0.5f, bz, ax * wpx, 0f, az * wpx, 0f, h * 0.5f, 0f,
                        BEAM_U0, BEAM_V0, BEAM_U1, BEAM_V1, 1f, 0.99f, 0.95f, 0.9f * k);
            }
        }

        // 2. a soft golden aura around the caster
        Vec3 ce = casterEye(g, pt);
        float cpx = (float) (ce.x - c.x), cpy = (float) (ce.y - 0.6D - c.y), cpz = (float) (ce.z - c.z);
        billboard(add, m, cpx, cpy, cpz, 2.6f * alive, GLOW_U, GLOW_V, GLOW_U + C128, GLOW_V + C128, 1f, 0.92f, 0.74f, 0.3f * alive);

        // 3. the gates
        for (Portal p : g.portals) {
            float o = oAge - p.open;
            if (o < 0f) continue;
            float k = Fx.easeOutBack(Fx.clamp01(o / 12f)) * alive;
            if (k < 0.01f) continue;
            float px = (float) (p.x - c.x), py = (float) (p.y - c.y), pz = (float) (p.z - c.z);
            if (px * lx + py * ly + pz * lz < -p.size * 4f) continue;
            double nx = tgt.x - p.x, ny = tgt.y - p.y, nz = tgt.z - p.z;
            double nl = Math.sqrt(nx * nx + ny * ny + nz * nz) + 1.0E-6D;
            nx /= nl; ny /= nl; nz /= nl;
            // the gate faces the opponent: a = n x up, b = a x n
            float ax = (float) -nz, az = (float) nx, al = Mth.sqrt(ax * ax + az * az);
            if (al < 1.0E-4f) { ax = 1f; az = 0f; } else { ax /= al; az /= al; }
            float bx = (float) (0f * nz - az * ny), by = (float) (az * nx - ax * nz), bz = (float) (ax * ny - 0f * nx);
            float s = p.size * k;
            int fr = ((int) (wallAge * 0.6f) + p.frame) & 15;
            quad(add, m, px, py, pz, ax * s, 0f, az * s, bx * s, by * s, bz * s,
                    frameU(fr), frameV(fr), frameU(fr) + C128, frameV(fr) + C128, 1f, 0.98f, 0.92f, 0.95f);
            float d2 = px * px + py * py + pz * pz;
            if (d2 < 160f * 160f) {
                billboard(add, m, px, py, pz, s * 2.3f, GLOW_U, GLOW_V, GLOW_U + C128, GLOW_V + C128, 1f, 0.88f, 0.66f, 0.2f);
            }
            if (age < FINALE && o > 4f && age - p.lastFire >= RELOAD && alive > 0.5f && d2 < 150f * 150f) {
                // the next blade, waiting in the gate, pointing at the opponent
                float len = 2.6f * p.bladeSize, off = len * 0.12f;
                weapon(blade, add, m, nm, px + (float) nx * off, py + (float) ny * off, pz + (float) nz * off,
                        (float) nx, (float) ny, (float) nz, len, p.variant, 0.5f * k, 0f);
            }
            if (o < 10f) {
                float f = 1f - o / 10f;
                billboard(add, m, px, py, pz, s * 3.4f * f + 0.4f, FLARE_U, GLOW_V, FLARE_U + C128, GLOW_V + C128, 1f, 0.99f, 0.95f, f);
            }
        }

        // 4. weapons flying (they leave from where the loaded blade stood)
        for (Sword s : g.flying) {
            float since = age - s.launch;
            if (since < 0f) continue;
            float len = 2.6f * s.size;
            float tip = len * 0.62f + s.speed * since;
            if (tip - len > s.dist) continue;
            float cx = (float) (s.sx + s.dx * (tip - len * 0.5f) - c.x), cy = (float) (s.sy + s.dy * (tip - len * 0.5f) - c.y),
                    cz = (float) (s.sz + s.dz * (tip - len * 0.5f) - c.z);
            if (cx * lx + cy * ly + cz * lz < -len) continue;
            weapon(blade, add, m, nm, cx, cy, cz, s.dx, s.dy, s.dz, len, s.variant, 0.55f, Math.min(since * s.speed, 7f * s.size));
        }

        // 5. the ground, bristling with blades
        for (Stuck s : g.stuck) {
            float since = wallAge - s.born;
            float f = 1f - Fx.smooth((since - (s.life - 14f)) / 14f);
            if (f < 0.05f) continue;
            float len = 2.6f * s.size * (0.55f + 0.45f * f);
            float tipOff = len * 0.32f;
            float cx = (float) (s.x + s.dx * (tipOff - len * 0.5f) - c.x), cy = (float) (s.y + s.dy * (tipOff - len * 0.5f) - c.y),
                    cz = (float) (s.z + s.dz * (tipOff - len * 0.5f) - c.z);
            if (cx * lx + cy * ly + cz * lz < -len) continue;
            float pulse = 0.18f + 0.1f * Mth.sin(wallAge * 0.2f + s.born);
            weapon(blade, add, m, nm, cx, cy, cz, s.dx, s.dy, s.dz, len, s.variant, pulse * f * alive, 0f);
        }

        // 5b. the ceiling of cloud and the wall of swords
        drawSky(g, wallAge, m, nm, add, blade, smoke, c, tgt);

        // 6. thousands of swords in rings round the caster
        drawRings(g, wallAge, pt, c, tgt, m, nm, add, blade);

        // 7a. swords swirling from the gates into the giant sword
        drawSwirl(g, age, c, m, nm, add, blade);

        // 7b. the giant sword (it has its own life: it outlasts the Gate)
        GateGiant.draw(g, age, pt, c, m, solid, add);
        for (int k = 0; k < 2; k++) {
            G f = g.flank[k];
            if (f == null) continue;
            float tf = age - (k == 0 ? Gate.FLANK_1 : Gate.FLANK_2);
            if (tf >= DROP_FROM - 6) GateGiant.draw(f, tf, pt, c, m, solid, add);
        }

        // 8. light, sparks and dust
        for (Bit b : g.bits) {
            float a = (wallAge - b.born) / b.life;
            if (a < 0f || a >= 1f) continue;
            float x = (float) (b.x + b.vx * pt - c.x), y = (float) (b.y + b.vy * pt - c.y), z = (float) (b.z + b.vz * pt - c.z);
            if (x * lx + y * ly + z * lz < -b.size * 3f && b.kind != GROUND_RING) continue;
            switch (b.kind) {
                case FLASH -> {
                    float f = (1f - a) * (1f - a);
                    billboard(add, m, x, y, z, b.size * (0.6f + 0.8f * a), FLARE_U, GLOW_V, FLARE_U + C128, GLOW_V + C128, 1f, 0.99f, 0.95f, f);
                    billboard(add, m, x, y, z, b.size * 1.6f, GLOW_U, GLOW_V, GLOW_U + C128, GLOW_V + C128, 1f, 0.9f, 0.7f, 0.5f * f);
                }
                case RING -> billboard(add, m, x, y, z, b.size * (0.2f + 0.8f * Fx.easeOutCubic(a)),
                        RING_U, GLOW_V, RING_U + C128, GLOW_V + C128, 1f, 0.95f, 0.82f, 1f - a);
                case GROUND_RING -> {
                    float s = b.size * (0.1f + 0.9f * Fx.easeOutCubic(a));
                    quad(add, m, x, y, z, s, 0f, 0f, 0f, 0f, s, RING_U, GLOW_V, RING_U + C128, GLOW_V + C128, 1f, 0.94f, 0.8f, (1f - a) * 0.9f);
                }
                case SMOKE -> {
                    float s = b.size * (0.7f + 0.6f * a), f = Fx.smooth(a / 0.15f) * (1f - a) * 0.75f;
                    float r = b.spin * (wallAge - b.born), co = Mth.cos(r), si = Mth.sin(r);
                    float ax = (rx * co + ux * si) * s, ay = (ry * co + uy * si) * s, az = (rz * co + uz * si) * s;
                    float bx = (ux * co - rx * si) * s, by = (uy * co - ry * si) * s, bz = (uz * co - rz * si) * s;
                    float v0 = b.spin > 0f ? SMOKE2_V : GLOW_V;
                    quad(smoke, m, x, y, z, ax, ay, az, bx, by, bz, SMOKE_U, v0, SMOKE_U + C128, v0 + C128, 0.86f, 0.8f, 0.72f, f);
                }
                case SPARK -> {
                    float sp = Mth.sqrt(b.vx * b.vx + b.vy * b.vy + b.vz * b.vz) + 1.0E-4f;
                    float dx = b.vx / sp, dy = b.vy / sp, dz = b.vz / sp, l = b.size * (1f - a) * 1.6f + 0.1f;
                    float sx = dy * -z - dz * -y, sy = dz * -x - dx * -z, sz = dx * -y - dy * -x;
                    float sl = Mth.sqrt(sx * sx + sy * sy + sz * sz);
                    if (sl < 1.0E-4f) { sx = rx; sy = ry; sz = rz; } else { sx /= sl; sy /= sl; sz /= sl; }
                    float w = 0.06f;
                    quad(add, m, x - dx * l * 0.5f, y - dy * l * 0.5f, z - dz * l * 0.5f, sx * w, sy * w, sz * w,
                            dx * l * 0.5f, dy * l * 0.5f, dz * l * 0.5f, SPARK_U0, SPARK_V0, SPARK_U1, SPARK_V1, 1f, 0.96f, 0.82f, 1f - a);
                }
                default -> billboard(add, m, x, y, z, b.size * (1f - a * 0.5f), EMBER_U0, EMBER_V0, EMBER_U1, EMBER_V1,
                        1f, 0.92f, 0.74f, 1f - a);
            }
        }
    }

    private static void drawSky(G g, float age, Matrix4f m, Matrix3f nm, VertexConsumer add, VertexConsumer blade, VertexConsumer smoke,
                                Vec3 c, Vec3 tgt) {
        float ck = Fx.smooth((age - 50f) / 70f) * (1f - Fx.smooth((age - (DURATION - 20f)) / 30f));
        if (ck > 0.02f) {
            float[] p = new float[3];
            double top = g.oy + RISE + 62.0D;
            for (int k = 0; k + 2 < g.cloud.length; k += 3) {
                p[0] = (float) (g.cloud[k] - c.x); p[1] = (float) (top + g.cloud[k + 1] - c.y); p[2] = (float) (g.cloud[k + 2] - c.z);
                GateGiant.flatQuad(smoke, m, p, 34f + (k % 7) * 3f, k * 0.7f + age * 0.002f, SMOKE_U, SMOKE2_V, SMOKE_U + C128, SMOKE2_V + C128,
                        0.16f, 0.18f, 0.26f, 0.62f * ck);
            }
        }
        if (g.wall.length == 0 || age < 88f || age >= SWIRL_FROM) return;
        int n = g.wall.length / 4;
        for (int i = 0; i < n; i++) {
            // the middle appears first and it spreads outward
            float k = Fx.smooth((age - (88f + g.wall[i * 4 + 3] * 90f)) / 10f);
            if (k < 0.02f) continue;
            float cx = (float) (g.wall[i * 4] - c.x), cy = (float) (g.wall[i * 4 + 1] + Mth.sin(age * 0.05f + i) * 0.25f - c.y), cz = (float) (g.wall[i * 4 + 2] - c.z);
            if (cx * lx + cy * ly + cz * lz < -4f) continue;
            double dx = tgt.x - g.wall[i * 4], dy = tgt.y - g.wall[i * 4 + 1], dz = tgt.z - g.wall[i * 4 + 2];
            double dl = Math.sqrt(dx * dx + dy * dy + dz * dz) + 1.0E-6D;
            weapon(blade, add, m, nm, cx, cy, cz, (float) (dx / dl), (float) (dy / dl), (float) (dz / dl), 6.4f * k, (i * 5) & 7, 0.4f * k, 0f);
        }
    }

    private static void drawRings(G g, float age, float pt, Vec3 c, Vec3 tgt, Matrix4f m, Matrix3f nm, VertexConsumer add, VertexConsumer blade) {
        if (g.ringR.length == 0) return;
        float grow = Fx.smooth((age - 34f) / 60f);
        float out = 1f - Fx.smooth((age - SWIRL_FROM) / 40f);
        float k = grow * out;
        if (k < 0.04f) return;
        Vec3 ce = casterEye(g, pt);
        float ox = (float) (ce.x - c.x), oy = (float) (ce.y - 0.2D - c.y), oz = (float) (ce.z - c.z);
        float spread = Mth.lerp(grow, 0.25f, 1f) * (1f + 0.6f * (1f - out));
        int variantShift = 0;
        float gx = (float) (tgt.x - c.x), gy = (float) (tgt.y - c.y), gz = (float) (tgt.z - c.z);
        for (int i = 0; i < g.ringR.length; i++) {
            float rad = g.ringR[i] * spread, ph = g.ringPh[i] + g.ringW[i] * age;
            int n = g.ringN[i];
            int b6 = i * 6;
            float ux = g.ringAx[b6], uy = g.ringAx[b6 + 1], uz = g.ringAx[b6 + 2], vx = g.ringAx[b6 + 3], vy = g.ringAx[b6 + 4], vz = g.ringAx[b6 + 5];
            float dir = g.ringW[i] >= 0f ? 1f : -1f;
            float len = (1.5f + 0.9f * ((i * 7) % 5) / 4f) * k;
            float step = 6.2832f / n;
            for (int j = 0; j < n; j++) {
                float a = ph + step * j, ca = Mth.cos(a), sa = Mth.sin(a);
                float px = ox + (ux * ca + vx * sa) * rad, py = oy + (uy * ca + vy * sa) * rad, pz = oz + (uz * ca + vz * sa) * rad;
                if (px * lx + py * ly + pz * lz < -len) continue;
                // every sword slants at the opponent (a little of the orbit still in it)
                float tx = (-ux * sa + vx * ca) * dir * 0.18f, ty = (-uy * sa + vy * ca) * dir * 0.18f, tz = (-uz * sa + vz * ca) * dir * 0.18f;
                float ex = gx - px, ey = gy - py, ez = gz - pz, el = Mth.sqrt(ex * ex + ey * ey + ez * ez) + 1.0E-4f;
                tx += ex / el; ty += ey / el; tz += ez / el;
                float tl = Mth.sqrt(tx * tx + ty * ty + tz * tz) + 1.0E-4f;
                tx /= tl; ty /= tl; tz /= tl;
                weapon(blade, add, m, nm, px, py, pz, tx, ty, tz, len, (j + i + variantShift) & 7, (j & 3) == 0 ? 0.35f * k : 0f, 0f);
            }
        }
        // two rings of light turning round the caster's feet
        float dk = Fx.smooth((age - 30f) / 30f) * out;
        if (dk > 0.02f) {
            float[] p = {ox, oy - 1.3f, oz};
            GateGiant.flatQuad(add, m, p, 6.5f * dk, age * 0.02f, DIAL_U0, DIAL_V0, DIAL_U1, DIAL_V1, 1f, 0.97f, 0.88f, 0.8f * dk);
            p[1] = oy + 1.1f;
            GateGiant.flatQuad(add, m, p, 4.2f * dk, -age * 0.03f, DIAL_U0, DIAL_V0, DIAL_U1, DIAL_V1, 1f, 0.97f, 0.88f, 0.6f * dk);
        }
    }

    private static final double[] SW = new double[3];

    /** Where a swirling sword is at progress u (0..1): spiralling in round the giant sword's axis as it climbs to its spot. */
    private static void swirlPos(G g, Swirl s, float u, float age) {
        float e = u * u * (3f - 2f * u);
        double dx0 = s.x - g.ax, dz0 = s.z - g.az, d0 = Math.sqrt(dx0 * dx0 + dz0 * dz0);
        double ang = Math.atan2(dz0, dx0) + s.spin * e;
        double dd = d0 * Math.pow(1.0D - e, 1.4D) + 1.2D * (1.0D - e);
        SW[0] = g.ax + Math.cos(ang) * dd;
        SW[2] = g.az + Math.sin(ang) * dd;
        SW[1] = Mth.lerp(e, (float) s.y, (float) (GateGiant.tipY(g, age) + s.hgt)) + Math.sin(e * Math.PI) * s.arc;
    }

    private static void drawSwirl(G g, float age, Vec3 c, Matrix4f m, Matrix3f nm, VertexConsumer add, VertexConsumer blade) {
        if (g.swirl.isEmpty() || !g.finaleSet) return;
        for (Swirl s : g.swirl) {
            float u = (age - s.born) / s.dur;
            if (u < 0f || u >= 1f) continue;
            swirlPos(g, s, u, age);
            double x = SW[0], y = SW[1], z = SW[2];
            float cx = (float) (x - c.x), cy = (float) (y - c.y), cz = (float) (z - c.z);
            float len = 2.6f * s.size;
            if (cx * lx + cy * ly + cz * lz < -len) continue;
            swirlPos(g, s, Math.min(1f, u + 0.04f), age);
            float dx = (float) (SW[0] - x), dy = (float) (SW[1] - y), dz = (float) (SW[2] - z);
            float dl = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            if (dl < 1.0E-5f) continue;
            weapon(blade, add, m, nm, cx, cy, cz, dx / dl, dy / dl, dz / dl, len, s.variant, 0.6f, 4f * s.size);
        }
    }

    // ---------------------------------------------------------------- the film grade (the caster's view only)

    private static void openFilm(Minecraft mc) {
        closeFilm();
        if (filmBroken || !TOAConfig.GATE_FILM.get()) return;
        try {
            film = new PostChain(mc.getTextureManager(), mc.getResourceManager(), mc.getMainRenderTarget(),
                    new ResourceLocation(TrueOneAboveMod.MODID, "shaders/post/gate.json"));
            filmW = mc.getWindow().getWidth();
            filmH = mc.getWindow().getHeight();
            film.resize(filmW, filmH);
            findPasses();
        } catch (Exception | LinkageError e) {
            filmBroken = true;
            film = null;
            com.mojang.logging.LogUtils.getLogger().warn("TheTrueOneAbove: the Gate's film grade couldn't load ({}); playing without it", e.toString());
        }
    }

    private static void closeFilm() {
        if (film != null) {
            film.close();
            film = null;
        }
        filmPasses = List.of();
    }

    /** The film's passes, found once per chain (by type: works with any mappings). */
    private static List<PostPass> filmPasses = List.of();

    @SuppressWarnings("unchecked")
    private static void findPasses() {
        filmPasses = List.of();
        if (film == null) return;
        try {
            for (Field f : PostChain.class.getDeclaredFields()) {
                if (!List.class.isAssignableFrom(f.getType())) continue;
                f.setAccessible(true);
                List<?> l = (List<?>) f.get(film);
                if (!l.isEmpty() && l.get(0) instanceof PostPass) { filmPasses = (List<PostPass>) l; return; }
            }
        } catch (Exception | LinkageError e) {
            // uniforms keep their defaults
        }
    }

    private static void uniform(String name, float v) {
        for (PostPass p : filmPasses) p.getEffect().safeGetUniform(name).set(v);
    }

    /** Before the HUD is drawn: grade the world image. */
    public static void filmPass(float pt) {
        G g = localGate;
        if (g == null || film == null) return;
        long t0 = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getWidth(), h = mc.getWindow().getHeight();
        if (w != filmW || h != filmH) { filmW = w; filmH = h; film.resize(w, h); }
        float age = story(g, pt);
        float inten = Fx.smooth(age / 20f) * (1f - Fx.smooth((age - (DURATION - 18f)) / 18f));
        uniform("Intensity", 0.92f * inten);
        uniform("Flash", Math.min(1f, g.flash));
        uniform("Aberration", Math.min(1f, g.shake * 0.6f));
        uniform("Quality", q());
        float night = 0.62f * Fx.smooth((age - 30f) / 50f) * (1f - Fx.smooth((age - (DURATION - 30f)) / 30f));
        uniform("Night", night);
        uniform("Ink", g.ink > 0.4f ? 1f : 0f);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        film.process(pt);
        mc.getMainRenderTarget().bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        com.trueoneabove.Perf.CLIENT_FRAME.add(com.trueoneabove.Perf.F_FILM, t0);
    }

    /** The HUD is hidden while the camera directs. */
    public static boolean hidesHud() { return localGate != null && TOAConfig.GATE_CAMERA.get(); }

    /** After the HUD: letterbox, and the flashes when there's no film grade. */
    public static void overlay(GuiGraphics gg, int w, int h, float pt) {
        G g = localGate;
        if (g == null) return;
        float age = story(g, pt);
        float k = Fx.easeOutCubic(age / 18f) * (1f - Fx.smooth((age - (DURATION - 16f)) / 16f));
        if (g.holding) k *= 1f - 0.75f * Fx.smooth((g.held + pt) / 12f);
        int bar = (int) (Math.max((h - w / 2.39f) * 0.5f, h * 0.09f) * k);
        if (bar > 0) {
            gg.fill(0, 0, w, bar, 0xFF000000);
            gg.fill(0, h - bar, w, h, 0xFF000000);
        }
        if (age >= DROP_FROM - 2 && age < FINALE_HIT + 4) {
            float sk = 1f - Fx.smooth((age - FINALE_HIT) / 4f);
            java.util.Random lr = new java.util.Random(7);
            for (int i = 0; i < 46; i++) {
                int x = lr.nextInt(w), len = (int) (h * (0.15f + lr.nextFloat() * 0.4f)), y0 = (int) (((age * (0.05f + lr.nextFloat() * 0.06f) * h * 0.1f) + lr.nextFloat() * h) % h);
                int a = (int) (110 * sk * (0.4f + lr.nextFloat() * 0.6f));
                gg.fill(x, Math.max(0, y0 - len), x + 1 + lr.nextInt(2), y0, (a << 24) | 0xFFFFFF);
            }
        }
        if (film == null && g.flash > 0.02f) {
            int a = (int) (Math.min(1f, g.flash) * 255f);
            gg.fill(0, 0, w, h, (a << 24) | 0xFFF8EC);
        }
        if (g.holding) {
            Minecraft mc = Minecraft.getInstance();
            float in = Fx.smooth((g.held + pt) / 10f), pulse = 0.75f + 0.25f * Mth.sin((ClientState.tick + pt) * 0.25f);
            String line1 = "Right-click to unleash the swords";
            int left = Math.max(0, (g.waitMax - g.held + 19) / 20);
            String line2 = "(or Alt)  -  they fly on their own in " + left + "s";
            int a1 = (int) (255 * in * pulse), a2 = (int) (200 * in);
            if (a1 > 8) gg.drawString(mc.font, line1, (w - mc.font.width(line1)) / 2, h - 64, (a1 << 24) | 0xFFF3D6, true);
            if (a2 > 8) gg.drawString(mc.font, line2, (w - mc.font.width(line2)) / 2, h - 51, (a2 << 24) | 0xC9B98F, true);
        }
    }

    // ---------------------------------------------------------------- the camera

    private static Method setPosition;
    private static boolean setPositionBroken;
    private static double camX, camY, camZ, lookX, lookY, lookZ;
    private static float camFov, camRoll;
    private static long camKey = Long.MIN_VALUE;
    private static boolean camValid;

    private static void put(double px, double py, double pz, double qx, double qy, double qz, float fov, float roll) {
        camX = px; camY = py; camZ = pz; lookX = qx; lookY = qy; lookZ = qz; camFov = fov; camRoll = roll;
    }

    /** Works out this frame's shot (cached per frame). */
    private static boolean frame(float pt) {
        G g = localGate;
        Minecraft mc = Minecraft.getInstance();
        if (g == null || mc.player == null || mc.level == null || !TOAConfig.GATE_CAMERA.get() || setPositionBroken) return false;
        long key = ((long) ClientState.tick << 32) ^ Float.floatToIntBits(pt);
        if (key == camKey) return camValid;
        camKey = key;
        float t = story(g, pt);
        if (t < 0f || t >= DURATION) { camValid = false; return false; }
        Vec3 P = mc.player.getPosition(pt).add(0.0D, 1.5D, 0.0D);
        Vec3 Tt = targetNow(g, pt);
        shot(g, t, P, Tt, pt);
        if (g.holding) holdShot(g, mc, pt);
        // a little life in the hand-held camera
        camX += Math.sin(t * 0.21D) * 0.05D;
        camY += Math.sin(t * 0.17D + 1.3D) * 0.04D;
        camZ += Math.cos(t * 0.19D + 0.7D) * 0.05D;
        // never inside the ground
        BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 12; i++) {
            bp.set(Mth.floor(camX), Mth.floor(camY), Mth.floor(camZ));
            if (!mc.level.getBlockState(bp).isSolidRender(mc.level, bp)) break;
            camY += 1.0D;
        }
        camValid = true;
        return true;
    }

    private static double lerp(double t, double a, double b) { return a + (b - a) * t; }

    /**
     * While the Gate waits: over the caster's shoulder, looking wherever they look (that's what the swords will be
     * unleashed on), eased in from the shot it was holding on.
     */
    private static void holdShot(G g, Minecraft mc, float pt) {
        Vec3 eye = mc.player.getEyePosition(pt), look = mc.player.getViewVector(pt);
        double yaw = Math.toRadians(mc.player.getViewYRot(pt));
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx2 = -fz, rz2 = fx;
        double px = eye.x - fx * 3.6D + rx2 * 1.2D, py = eye.y + 0.9D, pz = eye.z - fz * 3.6D + rz2 * 1.2D;
        // never through a wall between the caster and the camera
        BlockHitResult hit = mc.level.clip(new ClipContext(eye, new Vec3(px, py, pz), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.BLOCK) {
            Vec3 h = hit.getLocation(), d = new Vec3(px, py, pz).subtract(eye);
            double len = d.length(), keep = Math.max(0.05D, eye.distanceTo(h) - 0.45D) / Math.max(1.0E-3D, len);
            px = eye.x + d.x * keep; py = eye.y + d.y * keep; pz = eye.z + d.z * keep;
        }
        double qx = eye.x + look.x * 40.0D, qy = eye.y + look.y * 40.0D, qz = eye.z + look.z * 40.0D;
        float u = Fx.smoother(Fx.clamp01((g.held + pt) / 24f));
        put(lerp(u, camX, px), lerp(u, camY, py), lerp(u, camZ, pz), lerp(u, lookX, qx), lerp(u, lookY, qy), lerp(u, lookZ, qz),
                Mth.lerp(u, camFov, 64f), camRoll * (1f - u));
    }

    /** The eleven shots. P: the caster's eye, T: the opponent, F/R: forward/right of the Gate. */
    private static void shot(G g, float t, Vec3 P, Vec3 T, float pt) {
        double fx = g.fx, fz = g.fz, rx2 = -g.fz, rz2 = g.fx;
        if (t < RISE_FROM) {
            // from the caster's own eyes, gliding round to the low hero angle
            float u = Fx.smoother(t / RISE_FROM);
            shot(g, RISE_FROM, P, T, pt);
            double ex = g.startEye.x, ey = g.startEye.y, ez = g.startEye.z;
            put(lerp(u, ex, camX), lerp(u, ey, camY), lerp(u, ez, camZ),
                    lerp(u, ex + g.startLook.x * 10.0D, lookX), lerp(u, ey + g.startLook.y * 10.0D, lookY),
                    lerp(u, ez + g.startLook.z * 10.0D, lookZ), Mth.lerp(u, g.startFov, camFov), 0f);
            return;
        }
        if (t < 80f) {
            // the rise: low, in front, looking up as they ascend
            float s = Fx.smoother((t - RISE_FROM) / (80f - RISE_FROM));
            put(g.ox + fx * 7.5D + rx2 * (2.6D - 3.2D * s), g.oy + 0.9D + 1.5D * s, g.oz + fz * 7.5D + rz2 * (2.6D - 3.2D * s),
                    P.x, P.y + 0.2D, P.z, 62f - 6f * s, 0f);
            return;
        }
        if (t < 150f) {
            // the reveal: wide, from the opponent's side, the sky filling with gates behind them
            float s = Fx.smoother((t - 80f) / 70f);
            put(P.x + fx * (24.0D - 6.0D * s) + rx2 * (-7.0D + 9.0D * s), P.y - 12.0D + 4.0D * s,
                    P.z + fz * (24.0D - 6.0D * s) + rz2 * (-7.0D + 9.0D * s),
                    P.x - fx * 2.4D, P.y + 3.0D + 1.5D * s, P.z - fz * 2.4D, 74f - 10f * s, 0f);
            return;
        }
        if (t < 215f) {
            // over the shoulder as the first volleys fly past
            float u = (t - 150f) / 65f;
            put(P.x - fx * (3.6D - 1.2D * u) + rx2 * 1.5D, P.y + 0.7D, P.z - fz * (3.6D - 1.2D * u) + rz2 * 1.5D,
                    T.x, T.y + 0.5D, T.z, 58f, -3f);
            return;
        }
        if (t < 280f) {
            // tracking alongside the stream of weapons
            float s = Fx.smoother((t - 215f) / 65f);
            double mx = lerp(0.3D + 0.4D * s, P.x, T.x), my = lerp(0.3D + 0.4D * s, P.y, T.y), mz = lerp(0.3D + 0.4D * s, P.z, T.z);
            double k = 0.55D + 0.25D * s;
            put(mx + rx2 * (11.0D - 2.0D * s), my + 5.0D - 2.0D * s, mz + rz2 * (11.0D - 2.0D * s),
                    lerp(k, P.x, T.x), lerp(k, P.y, T.y), lerp(k, P.z, T.z), 68f, 0f);
            return;
        }
        if (t < 345f) {
            // ground zero: down by the opponent, looking up into the rain
            float s = Fx.smoother((t - 280f) / 65f);
            double gy = groundAt(T.x, T.z, T.y - 1.0D);
            double k = 0.35D + 0.1D * s;
            put(T.x + fx * (7.5D - 1.5D * s) + rx2 * (-4.5D + 1.5D * s), gy + 1.0D + 0.4D * s,
                    T.z + fz * (7.5D - 1.5D * s) + rz2 * (-4.5D + 1.5D * s),
                    lerp(k, T.x, P.x), lerp(k, T.y, P.y) + 1.0D, lerp(k, T.z, P.z), 80f - 6f * s, 0f);
            return;
        }
        if (t < 410f) {
            // the god's eye, turning slowly
            float s = Fx.smoother((t - 345f) / 65f);
            double k = 0.12D * s;
            put(T.x - fx * (3.0D + 9.0D * s) + rx2 * 3.0D, T.y + 26.0D + 8.0D * s, T.z - fz * (3.0D + 9.0D * s) + rz2 * 3.0D,
                    lerp(k, T.x, P.x), lerp(k, T.y, P.y), lerp(k, T.z, P.z), 62f, 12f - 24f * s);
            return;
        }
        if (t < 470f) {
            // the king: circling them, the Gate blazing behind
            float s = Fx.smoother((t - 410f) / 60f);
            double ang = -0.95D + 1.9D * s, ca = Math.cos(ang), sa = Math.sin(ang);
            double dx = fx * ca + rx2 * sa, dz = fz * ca + rz2 * sa;
            put(P.x + dx * 7.5D, P.y + 0.2D + 0.6D * s, P.z + dz * 7.5D, P.x - fx * 1.5D, P.y + 0.3D, P.z - fz * 1.5D, 50f, 0f);
            return;
        }
        if (t < FINALE) {
            // everything at once, wide
            float s = Fx.smoother((t - 470f) / 50f);
            double mx = (P.x + T.x) * 0.5D, my = (P.y + T.y) * 0.5D, mz = (P.z + T.z) * 0.5D;
            put(mx + rx2 * (42.0D - 6.0D * s) - fx * 6.0D * s, my + 12.0D + 4.0D * s, mz + rz2 * (42.0D - 6.0D * s) - fz * 6.0D * s,
                    mx, my + 4.0D, mz, 74f, 0f);
            return;
        }
        if (t < 575f) {
            // the finale: low and far back, looking up as the sword is forged, then as it falls and strikes
            float s = Fx.smoother((t - FINALE) / 55f);
            double gx = g.finaleSet ? g.ax : T.x, gy = g.finaleSet ? g.ay : groundAt(T.x, T.z, T.y - 1.0D), gz = g.finaleSet ? g.az : T.z;
            double tip = g.finaleSet ? GateGiant.tipY(g, t) - gy : 30.0D;
            double lookUp = t < DROP_FROM ? 52.0D - 6.0D * s : Math.max(8.0D, tip + 12.0D);
            if (t >= FINALE_HIT) lookUp = 10.0D + 4.0D * Fx.smoother((t - FINALE_HIT) / 15f);
            double back = 52.0D - 10.0D * s;
            put(gx + fx * back + rx2 * (12.0D - 6.0D * s), gy + 2.0D + 2.0D * s, gz + fz * back + rz2 * (12.0D - 6.0D * s),
                    gx, gy + lookUp, gz, 80f - 6f * s, 0f);
            return;
        }
        // the return: back to the caster's own eyes
        float s = Fx.smoother((t - 575f) / (DURATION - 575f));
        shot(g, 574.9f, P, T, pt);
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.player.getEyePosition(pt), look = mc.player.getViewVector(pt);
        put(lerp(s, camX, eye.x), lerp(s, camY, eye.y), lerp(s, camZ, eye.z),
                lerp(s, lookX, eye.x + look.x * 10.0D), lerp(s, lookY, eye.y + look.y * 10.0D), lerp(s, lookZ, eye.z + look.z * 10.0D),
                Mth.lerp(s, camFov, g.startFov), 0f);
    }

    /** ComputeFov: the shot's lens. Returns true when the Gate owns the camera. */
    public static boolean fov(ViewportEvent.ComputeFov event) {
        if (!frame((float) event.getPartialTick())) return false;
        event.setFOV(camFov);
        return true;
    }

    /** ComputeCameraAngles: where the camera is and where it looks. Returns true when the Gate owns the camera. */
    public static boolean camera(ViewportEvent.ComputeCameraAngles event) {
        float pt = (float) event.getPartialTick();
        if (!frame(pt)) return false;
        G g = localGate;
        double dx = lookX - camX, dy = lookY - camY, dz = lookZ - camZ;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        float t = ClientState.tick + pt;
        float sh = g == null ? 0f : g.shake * TOAConfig.SHAKE.get().floatValue();
        yaw += Mth.sin(t * 0.11f) * 0.35f + Mth.cos(t * 1.3f) * sh * 1.4f;
        pitch += Mth.cos(t * 0.13f) * 0.25f + Mth.sin(t * 1.7f) * sh * 1.2f;
        // if the camera can't be moved on this setup, leave the normal camera alone rather than half-direct it
        if (!moveCamera(event.getCamera(), new Vec3(camX, camY, camZ))) return false;
        event.setYaw(yaw);
        event.setPitch(Mth.clamp(pitch, -89.9f, 89.9f));
        event.setRoll(camRoll + Mth.sin(t * 2.3f) * sh * 1.6f);
        Minecraft mc = Minecraft.getInstance();
        if (g != null && mc.player != null && !g.holding) face(mc.player, g, pt);
        return true;
    }

    /** Camera#setPosition is protected: found once by its signature (works with any mappings). */
    private static boolean moveCamera(Camera cam, Vec3 pos) {
        if (setPositionBroken) return false;
        try {
            if (setPosition == null) {
                for (Method mth : Camera.class.getDeclaredMethods()) {
                    Class<?>[] ps = mth.getParameterTypes();
                    if (ps.length == 1 && ps[0] == Vec3.class && mth.getReturnType() == void.class) {
                        mth.setAccessible(true);
                        setPosition = mth;
                        break;
                    }
                }
                if (setPosition == null) { setPositionBroken = true; return false; }
            }
            setPosition.invoke(cam, pos);
            return true;
        } catch (Exception | LinkageError e) {
            setPositionBroken = true;
            com.mojang.logging.LogUtils.getLogger().warn("TheTrueOneAbove: couldn't direct the camera ({}); the Gate plays from your normal view", e.toString());
            return false;
        }
    }
}
