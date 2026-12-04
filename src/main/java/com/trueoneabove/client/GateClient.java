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
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
    /** The rise: gathering on the ground, lifting off at RISE_FROM, the launch at LAUNCH, the top at PEAK, settled by RISE_TO. */
    static final int RISE_FROM = 24, LAUNCH = 34, PEAK = 70, RISE_TO = 80;
    static final int OPEN_FROM = 68, OPEN_TO = 200;
    static final int FIRE_START = Gate.FIRE_START, ALL_AT_ONCE = Gate.ALL_AT_ONCE;
    static final int FINALE = Gate.FINALE, FINALE_HIT = Gate.FINALE_HIT;
    /**
     * The last sword, counted back from the strike: it falls for 18 ticks; a moment's stillness before that; it forms
     * from the tip up over 42; and before that the swords swirl round where it will hang for five seconds.
     */
    static final int DROP_FROM = FINALE_HIT - 18, FORGE_TO = DROP_FROM - 6, FORGE_FROM = FORGE_TO - 42, SWIRL_FROM = FORGE_FROM - 100;
    /** How long the swirl turns before the sword starts to form. */
    static final int VORTEX = FORGE_FROM - SWIRL_FROM;
    static final int CLOSE_FROM = FINALE_HIT + 22;
    /** The camera is under the coil (looking up) from here: a few ticks before the swords start to swirl, so it is already in place. */
    static final int CAM_COIL = SWIRL_FROM - 12;
    /** The last sword stands in its crater for a minute after it strikes, then burns away slowly (8 seconds). */
    static final int LINGER = 1200, DISSOLVE_FROM = Gate.FINALE_HIT + LINGER, SWORD_GONE = DISSOLVE_FROM + 160;
    /** The blades in the ground: they stay as long, then sink and fade over 4 seconds. */
    static final int STUCK_FADE = 80;
    /** Ticks before a gate that has fired shows its next blade. */
    static final int RELOAD = 8;
    static final double RISE = 22.0D;
    /** Ticks a weapon takes to slide out of its gate after a shot (the first one out of a new gate: EMERGE_FIRST). */
    static final float EMERGE = 6f, EMERGE_FIRST = 12f;
    /** Ticks the light gathers into a gate's spot before it opens. */
    static final float GATHER = 7f;
    /** The shots of the swirl: under it, wide round it, riding round with it, under the sword as it forms. */
    static final int CAM_WIDE = SWIRL_FROM + 34, CAM_RIDE = SWIRL_FROM + 74, CAM_FORM = FORGE_FROM + 8;
    /** Camera cuts (a quick flash of light on each). */
    private static final int[] CUTS = {150, 225, 300, 350, 410, CAM_COIL, CAM_WIDE, CAM_RIDE, CAM_FORM, FINALE_HIT + 8};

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
        final int variant;
        int born;
        /** When (wall time) it starts to fade. */
        int fadeAt;

        Stuck(double x, double y, double z, float dx, float dy, float dz, float size, int variant, int born, int fadeAt) {
            this.x = x; this.y = y; this.z = z; this.dx = dx; this.dy = dy; this.dz = dz; this.size = size;
            this.variant = variant; this.born = born; this.fadeAt = fadeAt;
        }
    }

    /**
     * A sword in the swirl: it flies in from where it was (a gate, the wall, the halo) to its place in the vortex,
     * turns with it, then spirals in to its spot on the giant sword just as the sword forms there.
     */
    static final class Swirl {
        /** Where it came from, when, and how long it takes to reach the vortex. */
        final double x, y, z;
        final float born, join;
        /** Its place in the vortex: radius (before the vortex tightens), height above the giant sword's tip, angle. */
        final float r, h, ph;
        /** When it leaves the vortex for the sword, when it gets there, and where on the sword (blocks from the tip). */
        final float c0, c1, hgt;
        final float arc, size;
        final int variant;

        Swirl(double x, double y, double z, float born, float join, float r, float h, float ph, float c0, float c1, float hgt,
              float arc, float size, int variant) {
            this.x = x; this.y = y; this.z = z; this.born = born; this.join = join; this.r = r; this.h = h; this.ph = ph;
            this.c0 = c0; this.c1 = c1; this.hgt = hgt; this.arc = arc; this.size = size; this.variant = variant;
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
        /** A new opponent: where the aim was when it changed, and when (the aim glides over to them, never jumps). */
        int switchTick = -1000;
        double sx0, sy0, sz0;
        /** Where the camera was framing the strike before the last sword's spot was fixed, and when it was. */
        int finaleTick = -1000;
        double mfx, mfy, mfz;
        /** Which way the swirl turns. */
        final int vdir;
        /** Everything else the rain of small swords is hitting (entity ids, from the server; never the opponent). */
        int[] victims = new int[0];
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
        /**
         * The halo: a giant ring of swords all the way round the caster, rows of it stacked into a crown, with a
         * tighter ring inside and a wider one outside. Each row: radius, height, turn speed, phase, blade length, count.
         */
        float[] haloR = new float[0], haloY = new float[0], haloW = new float[0], haloPh = new float[0], haloLen = new float[0];
        int[] haloN = new int[0];
        float ink;
        boolean inkInvert;
        /** The two flanking giant swords: pseudo-gates drawn by the same model, striking a little after the main one. */
        G[] flank = new G[Gate.RING];
        /** A curved wall of swords behind the caster (x, y, z each), and a ceiling of dark cloud (x, z, size). */
        float[] wall = new float[0], cloud = new float[0];
        /**
         * The far gates, out across the sky to the horizon: x, y, z (from the cast), size, how far out (0 near .. 1
         * at the horizon, on a log scale) and frame, for each; and when each opens.
         */
        float[] far = new float[0];
        int[] farOpen = new int[0];
        float shake, flash;
        /**
         * The wait for the caster's word: the story clock stands at Gate.WAIT_AT while holding. held counts the ticks
         * it stood still (so the story age is the time since the cast minus held); light and sparks live on the wall
         * clock (story age + held), so they keep moving and fading while the story waits.
         */
        int waitMax, held;
        boolean holding, released, commandSent;
        /** "Let there be light": only the rise (pillar, sigil, climb, camera), no gates or swords; it lasts lightLen ticks. */
        boolean light;
        int lightLen;
        // the caster's own view when it all began (to cut away from and back to)
        Vec3 startEye, startLook;
        float startFov = 70f;

        G(UUID caster, int casterId, int start, long seed, double ox, double oy, double oz, float fx, float fz, boolean local) {
            this.caster = caster; this.casterId = casterId; this.start = start; this.seed = seed;
            this.ox = ox; this.oy = oy; this.oz = oz; this.fx = fx; this.fz = fz; this.local = local;
            this.vdir = (seed & 1L) == 0L ? 1 : -1;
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
    private static int capStuck() { return q() == 2 ? 1400 : q() == 1 ? 700 : 260; }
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
        if (local || TOAConfig.GATE_MUSIC_OTHERS.get()) GateMusic.start(g);
    }

    /**
     * "Let there be light": the Gate's own opening (the gathering light, the sigil, the launch up the pillar, the
     * cinematic crane) and nothing of the Gate after it: no gates, no swords. Plays for everyone in range.
     */
    public static void onLight(UUID id, int duration) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Player who = mc.level.getPlayerByUUID(id);
        if (who == null || who.distanceToSqr(mc.player) > 320.0 * 320.0) return;
        G old = GATES.remove(id);
        if (old != null && old == localGate) endLocal(old);
        boolean local = mc.player.getUUID().equals(id);
        float yaw = (float) Math.toRadians(who.yBodyRot);
        G g = new G(id, who.getId(), ClientState.tick, who.getUUID().getLeastSignificantBits() ^ 0x5DEECE66DL,
                who.getX(), who.getY(), who.getZ(), -Mth.sin(yaw), Mth.cos(yaw), local);
        g.light = true;
        g.lightLen = duration;
        g.targetId = -1;
        g.tx = g.ptx = who.getX() + g.fx * 20.0D; g.ty = g.pty = who.getY() + 1.0D; g.tz = g.ptz = who.getZ() + g.fz * 20.0D;
        g.targetTick = ClientState.tick;
        GATES.put(id, g);
        play(SoundEvents.BELL_RESONATE, who.getX(), who.getY() + 2, who.getZ(), 1.6f, 0.6f);
        play(SoundEvents.BEACON_ACTIVATE, who.getX(), who.getY() + 2, who.getZ(), 1.2f, 1.4f);
        if (local) beginLocal(g, mc);
    }

    /** How high the caster of a Let there be light is above the ground at story time t: the Gate's climb, then back down. */
    private static double liftLight(G g, double t) {
        double down = g.lightLen - 44, back = Fx.smooth((float) ((t - down) / 36.0D));
        double up = lift(Math.min(t, PEAK + 4.0D));
        double bob = t > RISE_TO && t < down ? Math.sin((t - RISE_TO) * 0.07D) * 0.25D : 0.0D;
        return (up + bob) * (1.0D - back);
    }

    public static void onTarget(Packets.GateTarget m) {
        G g = GATES.get(m.caster);
        if (g == null) return;
        Vec3 now = targetNow(g, 0f);
        if (m.targetId != g.targetId) {
            g.switchTick = ClientState.tick;
            g.sx0 = now.x; g.sy0 = now.y; g.sz0 = now.z;
        }
        g.ptx = now.x; g.pty = now.y; g.ptz = now.z;
        g.tx = m.x; g.ty = m.y; g.tz = m.z;
        g.targetId = m.targetId;
        g.targetTick = ClientState.tick;
    }

    public static void onVictims(Packets.GateVictims m) {
        G g = GATES.get(m.caster);
        if (g == null) return;
        g.victims = m.ids;
    }

    public static void onFinale(Packets.GateFinale m) {
        G g = GATES.get(m.caster);
        if (g == null) return;
        markFinale(g, m.x, m.y, m.z, m.radius, m.depth);
    }

    /** The last sword's spot is fixed (the server's word beats the client's own guess). */
    private static void markFinale(G g, double x, double y, double z, int r, int d) {
        boolean was = g.finaleSet;
        // the camera glides from where it framed the strike before (the ground under the opponent) to the real spot
        if (was) {
            g.mfx = g.ax; g.mfy = g.ay; g.mfz = g.az;
        } else {
            Vec3 t = targetNow(g, 0f);
            g.mfx = t.x; g.mfy = groundAt(t.x, t.z, t.y - 1.0D); g.mfz = t.z;
        }
        g.finaleTick = ClientState.tick;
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
        if (localGate != null && localGate.light) return false;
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
        GateMusic.stopAll();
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
        buildHalo(g, r);
        buildFar(g, r, hx, hy, hz);
    }

    /** The far gates: from 70 blocks out to 3200, the horizon in every direction. */
    static final double FAR_MIN = 70.0D, FAR_MAX = 3200.0D;

    /**
     * Hundreds more gates across the whole sky, out to the horizon thousands of blocks away: they open in a wave
     * running outward from the caster, so by the time the swords can fly the sky is full of them as far as you can
     * see. They only watch (no sword could cross that far in time), and flare when every gate fires at once.
     */
    private static void buildFar(G g, Random r, double hx, double hy, double hz) {
        int n = q() == 2 ? 1500 : q() == 1 ? 900 : 450;
        g.far = new float[n * 6];
        g.farOpen = new int[n];
        double span = Math.log(FAR_MAX / FAR_MIN);
        for (int i = 0; i < n; i++) {
            double az = r.nextDouble() * Math.PI * 2.0D;
            // more of them low down, towards the horizon
            double el = Math.toRadians(1.5D + 66.0D * Math.pow(r.nextDouble(), 1.7D));
            double v = r.nextDouble(), d = FAR_MIN * Math.exp(v * span);
            boolean big = r.nextFloat() < 0.06f;
            // sized by how big they look (degrees across), not in blocks
            double look = Math.toRadians(big ? 2.2D + 2.0D * r.nextDouble() : 0.45D + 1.1D * Math.pow(r.nextDouble(), 1.5D));
            int o = i * 6;
            g.far[o] = (float) (hx - g.ox + Math.cos(az) * Math.cos(el) * d);
            g.far[o + 1] = (float) (hy - g.oy + Math.sin(el) * d);
            g.far[o + 2] = (float) (hz - g.oz + Math.sin(az) * Math.cos(el) * d);
            g.far[o + 3] = (float) (d * Math.tan(look));
            g.far[o + 4] = (float) v;
            g.far[o + 5] = r.nextInt(16);
            // the wave: the nearest first, the horizon last, all open before the swords can fly
            g.farOpen[i] = Math.min(OPEN_TO + 20, OPEN_FROM + 14 + (int) (v * (OPEN_TO + 6 - OPEN_FROM - 14)) + r.nextInt(12));
        }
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
        int nr = q() == 2 ? 30 : q() == 1 ? 20 : 10, per = q() == 2 ? 300 : q() == 1 ? 220 : 110;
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

    /**
     * The giant ring of swords round the caster (see G.haloR): about 3900 swords, 2300 on Medium, 1300 on Low. The
     * inner ring stays as thin as it was (it is near enough to be drawn as solid swords, which the barrage needs);
     * the crown, the wide ring and the far ring outside it are where the extra swords go.
     */
    private static void buildHalo(G g, Random r) {
        float dens = q() == 2 ? 1f : q() == 1 ? 0.6f : 0.33f;
        // radius, height, blade length, spacing round the ring
        float[][] rows = {
                {26f, -1.6f, 2.2f, 1.1f}, {26f, 1.6f, 2.2f, 1.1f},
                {44.4f, -9.6f, 2.8f, 0.95f}, {43.2f, -6.4f, 3.0f, 0.95f}, {42.6f, -3.2f, 3.0f, 0.95f}, {42f, 0f, 3.2f, 0.95f},
                {42.6f, 3.2f, 3.0f, 0.95f}, {43.2f, 6.4f, 3.0f, 0.95f}, {44.4f, 9.6f, 2.8f, 0.95f},
                {60f, -6f, 3.6f, 1.15f}, {59f, 0.5f, 3.8f, 1.15f}, {60f, 7f, 3.6f, 1.15f},
                {78f, -3f, 4.2f, 1.4f}, {78f, 4f, 4.2f, 1.4f},
        };
        int n = rows.length;
        g.haloR = new float[n]; g.haloY = new float[n]; g.haloW = new float[n]; g.haloPh = new float[n]; g.haloLen = new float[n];
        g.haloN = new int[n];
        for (int i = 0; i < n; i++) {
            float[] w = rows[i];
            g.haloR[i] = w[0]; g.haloY[i] = w[1]; g.haloLen[i] = w[2];
            // neighbouring rows turn opposite ways, slower the wider they are
            g.haloW[i] = ((i & 1) == 0 ? 1f : -1f) * (0.12f / w[0]) * (0.8f + r.nextFloat() * 0.4f);
            g.haloPh[i] = r.nextFloat() * 6.2832f;
            g.haloN[i] = Math.max(24, (int) (6.2832f * w[0] / w[3] * dens));
        }
    }

    /** Where halo sword j of row i is at wall time t, round the point (cx, cy, cz). */
    private static void haloPos(G g, int i, int j, float t, double cx, double cy, double cz, double[] out) {
        double a = g.haloPh[i] + g.haloW[i] * t + 6.283185307179586D * j / g.haloN[i];
        out[0] = cx + Math.cos(a) * g.haloR[i];
        out[1] = cy + g.haloY[i] + 0.35D * Math.sin(t * 0.04D + i * 1.7D + j * 0.21D);
        out[2] = cz + Math.sin(a) * g.haloR[i];
    }

    // ---------------------------------------------------------------- where things are

    /** Where the swords (and the camera) aim: the opponent, gliding over for half a second when it changes. */
    private static Vec3 targetNow(G g, float pt) {
        Vec3 raw = targetRaw(g, pt);
        float k = (ClientState.tick - g.switchTick + pt) / 10f;
        if (k >= 1f) return raw;
        float e = Fx.smooth(k);
        return new Vec3(Mth.lerp(e, g.sx0, raw.x), Mth.lerp(e, g.sy0, raw.y), Mth.lerp(e, g.sz0, raw.z));
    }

    private static Vec3 targetRaw(G g, float pt) {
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
        // Distant Horizons' threads back off while a Gate plays out (it's the heaviest thing on screen)
        if (!GATES.isEmpty() && TOAConfig.DH_YIELD.get()) com.trueoneabove.compat.DistantHorizonsCompat.busy(40);
        RandomSource rnd = mc.level.random;
        Iterator<G> it = GATES.values().iterator();
        while (it.hasNext()) {
            G g = it.next();
            // the people in the scene are never hidden by an occlusion culler (Entity Culling): the swords themselves
            // are drawn by this mod's own renderer, not as entities, so no culler can touch them
            Entity cullCaster = mc.level.getEntity(g.casterId), cullTarget = g.targetId >= 0 ? mc.level.getEntity(g.targetId) : null;
            if (cullCaster != null) cullCaster.noCulling = true;
            if (cullTarget != null) cullTarget.noCulling = true;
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
            if (g.light && age >= g.lightLen) {
                if (g == localGate) endLocal(g);
                it.remove();
                continue;
            }
            // the last sword outlives the Gate: it stands in its crater, then burns away
            boolean linger = g.finaleHit && age < SWORD_GONE + Gate.FLANK_LAST + 6;
            if (!linger && (age > DURATION + 50 || (g.end >= 0 && now - g.end > 50))) {
                if (g == localGate) endLocal(g);
                it.remove();
                GateMusic.gone(g);
                continue;
            }
            if (g == localGate && (age >= DURATION || g.end >= 0)) endLocal(g);
            long ts = System.nanoTime();
            simulate(g, age, rnd);
            com.trueoneabove.Perf.CLIENT_TICK.add(com.trueoneabove.Perf.C_SIM, ts);
            if (g == localGate) {
                long tc = System.nanoTime();
                controlLocal(g, age, mc);
                com.trueoneabove.Perf.CLIENT_TICK.add(com.trueoneabove.Perf.C_CTRL, tc);
            }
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
        if (g.ink < 0.4f) g.inkInvert = false;
        if (!g.holding && !g.light) beats(g, age);
        if (g.light) {
            if (age <= PEAK) riseFx(g, age, rnd);
            if (g.local) {
                if (age == 2) trauma(g, 0.2f);
                // the light fades into the sky: a last white flash as it ends
                if (age == g.lightLen - 36) { trauma(g, 0.6f); g.flash = Math.max(g.flash, 0.8f); }
            }
            return;
        }
        if (!g.holding && g.end < 0 && age <= PEAK) riseFx(g, age, rnd);
        if (age == BANG && g.end < 0) {
            // the gates burst open behind the caster
            Vec3 c = casterEye(g, 1f);
            add(g, new Bit(FLASH, c.x, c.y, c.z, 0f, 0f, 0f, 16f, age, 8, 0f));
            add(g, new Bit(RING, c.x, c.y, c.z, 0f, 0f, 0f, 30f, age, 14, 0f));
            play(SoundEvents.WARDEN_SONIC_BOOM, c.x, c.y, c.z, 0.8f, 1.3f);
            play(SoundEvents.BELL_RESONATE, c.x, c.y, c.z, 1.6f, 0.7f);
        }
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
            // the others round the opponent: where each one is now, and whether it stands on the ground
            int nv = 0;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                for (int id : g.victims) {
                    if (nv >= VX.length) break;
                    Entity e = mc.level.getEntity(id);
                    if (!(e instanceof LivingEntity le) || !le.isAlive() || e.isRemoved()) continue;
                    Vec3 vc = e.getBoundingBox().getCenter();
                    double gy = groundAt(vc.x, vc.z, e.getY() - 1.0D);
                    VX[nv] = vc.x; VY[nv] = vc.y; VZ[nv] = vc.z; VG[nv] = gy;
                    VW[nv] = Math.max(0.35D, e.getBbWidth() * 0.6D);
                    VON[nv] = e.getY() - gy < 3.0D;
                    nv++;
                }
            }
            // a share of the rain goes to them, more the more there are, the opponent still buried under the rest
            float toOthers = Math.min(0.42f, 0.14f * nv);
            for (Portal p : g.portals) {
                if (!p.opened || openAge(g, age) < p.open + 10) continue;
                p.acc += rate * p.rate;
                while (p.acc >= 1f) {
                    p.acc -= 1f;
                    if (g.flying.size() >= cap) continue;
                    if (nv > 0 && rnd.nextFloat() < toOthers) {
                        int v = rnd.nextInt(nv);
                        launch(g, p, age, rnd, new Vec3(VX[v], VY[v], VZ[v]), VON[v], VG[v], VW[v]);
                    } else {
                        launch(g, p, age, rnd, tgt, grounded, groundT, 1.0D);
                    }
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

        // blades in the ground stay a minute past the last sword's strike, then slowly sink and fade into motes of
        // light; past the budget, the oldest start fading early (never just vanish)
        int wallNow = age + g.held;
        if (g.stuck.size() > capStuck()) {
            int over = g.stuck.size() - capStuck();
            for (Stuck s : g.stuck) {
                if (over <= 0) break;
                if (s.fadeAt > wallNow) { s.fadeAt = wallNow; over--; }
            }
        }
        Iterator<Stuck> si = g.stuck.iterator();
        while (si.hasNext()) {
            Stuck s = si.next();
            int into = wallNow - s.fadeAt;
            if (into < 0) continue;
            // motes drift up off it as it goes
            if (into < STUCK_FADE && (into % 10) == (s.born & 7)) {
                float f = rnd.nextFloat() * 2.4f * s.size;
                add(g, new Bit(EMBER, s.x - s.dx * f, s.y - s.dy * f, s.z - s.dz * f,
                        (rnd.nextFloat() - 0.5f) * 0.02f, 0.025f + rnd.nextFloat() * 0.03f, (rnd.nextFloat() - 0.5f) * 0.02f,
                        0.3f, age, 30 + rnd.nextInt(20), 0f));
            }
            if (into < STUCK_FADE) continue;
            si.remove();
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

        // the finale: the swords gather and swirl for five seconds round where the last sword will hang, then pour
        // into it as it forms, tip first
        if (!g.finaleSet && age >= SWIRL_FROM - 2) {
            markFinale(g, tgt.x, grounded ? groundT : tgt.y - 1.0D, tgt.z, 0, 0);
        }
        if (age == SWIRL_FROM && g.finaleSet) {
            int cap = capSwirl();
            // the wall of swords breaks into it
            for (int i = 0; i + 3 < g.wall.length; i += 4) {
                Swirl w = swirl(g, g.wall[i], g.wall[i + 1], g.wall[i + 2], age, rnd, 2.2f, rnd.nextInt(8));
                if (w != null) g.swirl.add(w);
            }
            // and the giant ring round the caster breaks and pours in (half of what's left of the budget)
            if (g.haloR.length > 0) {
                Vec3 ce = casterEye(g, 1f);
                double[] hp = new double[3];
                int total = 0;
                for (int n : g.haloN) total += n;
                int want = Math.max(cap / 8, (cap - g.swirl.size()) / 2), stride = Math.max(1, total / Math.max(1, want));
                int idx = 0;
                for (int i = 0; i < g.haloR.length; i++) {
                    for (int j = 0; j < g.haloN[i]; j++, idx++) {
                        if (idx % stride != 0) continue;
                        haloPos(g, i, j, age + g.held, ce.x, ce.y - 0.2D, ce.z, hp);
                        Swirl w = swirl(g, hp[0], hp[1], hp[2], age, rnd, g.haloLen[i] * 0.8f, (i + j) & 7);
                        if (w != null) g.swirl.add(w);
                    }
                }
            }
        }
        // the gates pour more in for the first three seconds
        if (g.finaleSet && age > SWIRL_FROM && age < SWIRL_FROM + 60 && !g.portals.isEmpty() && g.swirl.size() < capSwirl()) {
            int per = capSwirl() / 4 / 60 + 1;
            for (int i = 0; i < per; i++) {
                Portal p = g.portals.get(rnd.nextInt(g.portals.size()));
                if (!p.opened) continue;
                Swirl w = swirl(g, p.x, p.y, p.z, age, rnd, 1.1f + rnd.nextFloat() * 1.3f, rnd.nextInt(8));
                if (w != null) g.swirl.add(w);
            }
        }
        if (g.finaleSet && age >= SWIRL_FROM && age < FORGE_FROM && (age - SWIRL_FROM) % 20 == 0 && g.end < 0) {
            // the roar of it, rising as it tightens
            double tip = GateGiant.tipY(g, age);
            float vs = (age - SWIRL_FROM) / (float) VORTEX;
            play(SoundEvents.TRIDENT_RIPTIDE_2, g.ax, tip + 40.0D, g.az, 4.0f, 0.5f + 0.5f * vs);
            if ((age - SWIRL_FROM) % 40 == 0) play(SoundEvents.ELYTRA_FLYING, g.ax, tip + 30.0D, g.az, 3.0f, 0.6f + 0.4f * vs);
        }
        if (g.finaleSet && age == FORGE_FROM && g.end < 0) {
            double tip = GateGiant.tipY(g, age);
            play(SoundEvents.BELL_RESONATE, g.ax, tip, g.az, 4.0f, 0.5f);
            play(SoundEvents.END_PORTAL_SPAWN, g.ax, tip + 20.0D, g.az, 4.0f, 0.8f);
        }
        if (!g.swirl.isEmpty()) {
            // a Gate cut short takes its swirl with it
            if (g.end >= 0 && !g.finaleHit && ClientState.tick - g.end > 12) g.swirl.clear();
            int keepS = 0;
            List<Swirl> sl = g.swirl;
            for (int i = 0, n = sl.size(); i < n; i++) {
                Swirl w = sl.get(i);
                if (age < w.c1) { sl.set(keepS++, w); continue; }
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
            for (int k = 0; k < Gate.RING; k++) {
                int delay = Gate.flankDelay(k);
                if (g.flank[k] == null) {
                    double[] p = Gate.flankPoint(new Vec3(g.ox, g.oy, g.oz), new Vec3(g.ax, g.ay, g.az), k);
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

    /** Where the others the rain is hitting are this tick (see G.victims): centre, ground under them, body size, on the ground. */
    private static final double[] VX = new double[16], VY = new double[16], VZ = new double[16], VG = new double[16], VW = new double[16];
    private static final boolean[] VON = new boolean[16];

    /**
     * One sword from gate p at tgt; it lands within a few blocks of it (spread 1) or right on a body that size (a
     * smaller spread: on a single mob a wide spread reads as misses).
     */
    private static void launch(G g, Portal p, int age, RandomSource rnd, Vec3 tgt, boolean grounded, double groundT, double size) {
        Sword s = new Sword();
        s.sx = p.x; s.sy = p.y; s.sz = p.z;
        double spread = size >= 1.0D ? 0.3D + 2.6D * Math.pow(rnd.nextDouble(), 0.8D) : size * (0.2D + 1.6D * rnd.nextDouble()),
                a = rnd.nextDouble() * Math.PI * 2.0D;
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
            g.stuck.addLast(new Stuck(ex, ey, ez, s.dx, s.dy, s.dz, s.size, s.variant, age + g.held,
                    FINALE_HIT + LINGER + g.held + rnd.nextInt(120)));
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
        double rise = g.light ? liftLight(g, age) : lift(age);
        double bob = !g.light && age > RISE_TO ? Math.sin((age - RISE_TO) * 0.07D) * 0.25D : 0.0D;
        double dx = Mth.clamp(g.ox - p.getX(), -1.2D, 1.2D), dy = Mth.clamp(g.oy + rise + bob - p.getY(), -1.2D, 1.2D),
                dz = Mth.clamp(g.oz - p.getZ(), -1.2D, 1.2D);
        p.setNoGravity(true);
        p.fallDistance = 0.0F;
        p.setDeltaMovement(dx, dy, dz);
        // while the Gate waits, the caster looks around and picks what to unleash it on
        if (!g.holding && !g.light) face(p, g, 1f);
    }

    /**
     * How high the caster is above the ground they cast from, at story time t: lifted onto their toes as the light
     * gathers, a slow levitation, then the launch (fast, easing out: never faster than the 1.2 blocks a tick the
     * movement allows), a little past the top, and settling back to RISE.
     */
    static double lift(double t) {
        if (t < RISE_FROM) return 0.45D * Fx.smooth((float) (t / RISE_FROM));
        if (t < LAUNCH) return 0.45D + 1.15D * Fx.smooth((float) ((t - RISE_FROM) / (LAUNCH - RISE_FROM)));
        if (t < PEAK) {
            double u = (t - LAUNCH) / (PEAK - LAUNCH);
            return 1.6D + (RISE + 0.6D - 1.6D) * (1.0D - (1.0D - u) * (1.0D - u));
        }
        return RISE + 0.6D * (1.0D - Fx.smooth((float) ((t - PEAK) / (RISE_TO - PEAK))));
    }

    /** The rise's light, dust and sound: the gathering, the launch, the trail, the top. */
    private static void riseFx(G g, int age, RandomSource rnd) {
        int q = q();
        Vec3 eye = casterEye(g, 1f);
        double feet = eye.y - 1.55D;
        // the gathering: motes drawn in along the ground, curling into the caster's feet
        if (age >= 6 && age < LAUNCH) {
            for (int i = 0, n = 1 + q; i < n; i++) {
                double a = rnd.nextDouble() * Math.PI * 2.0D, d = 5.0D + rnd.nextDouble() * 5.0D;
                float sp = (float) (d / 16.0D), ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                add(g, new Bit(EMBER, g.ox + ca * d, g.oy + 0.15D + rnd.nextDouble() * 0.7D, g.oz + sa * d,
                        -ca * sp - sa * sp * 0.6f, 0.0f, -sa * sp + ca * sp * 0.6f, 0.3f + rnd.nextFloat() * 0.25f, age, 16 + rnd.nextInt(6), 0f));
            }
        }
        if (age == LAUNCH) {
            // the launch: a flash at the feet, the ground thrown out in rings of dust and stone
            add(g, new Bit(FLASH, g.ox, g.oy + 0.6D, g.oz, 0f, 0f, 0f, 11f, age, 9, 0f));
            add(g, new Bit(RING, g.ox, g.oy + 1.0D, g.oz, 0f, 0f, 0f, 22f, age, 13, 0f));
            add(g, new Bit(GROUND_RING, g.ox, g.oy + 0.08D, g.oz, 0f, 0f, 0f, 17f, age, 28, 0f));
            add(g, new Bit(GROUND_RING, g.ox, g.oy + 0.14D, g.oz, 0f, 0f, 0f, 10f, age, 20, 0f));
            add(g, new Bit(GROUND_RING, g.ox, g.oy + 0.2D, g.oz, 0f, 0f, 0f, 5.5f, age, 13, 0f));
            for (int i = 0, n = 10 + 9 * q; i < n; i++) {
                double a = Math.PI * 2.0D * (i + rnd.nextDouble() * 0.6D) / n;
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a), sp = 0.45f + rnd.nextFloat() * 0.45f;
                add(g, new Bit(SMOKE, g.ox + ca * 1.2D, g.oy + 0.4D, g.oz + sa * 1.2D, ca * sp, 0.03f + rnd.nextFloat() * 0.04f, sa * sp,
                        2.0f + rnd.nextFloat() * 1.6f, age, 30 + rnd.nextInt(18), (rnd.nextFloat() - 0.5f) * 0.06f));
            }
            for (int i = 0, n = 8 + 7 * q; i < n; i++) {
                double a = rnd.nextDouble() * Math.PI * 2.0D;
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a), sp = 0.25f + rnd.nextFloat() * 0.5f;
                add(g, new Bit(SPARK, g.ox, g.oy + 0.3D, g.oz, ca * sp, 0.4f + rnd.nextFloat() * 0.5f, sa * sp, 0.9f, age, 16 + rnd.nextInt(10), 0f));
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                BlockState st = mc.level.getBlockState(BlockPos.containing(g.ox, g.oy - 0.5D, g.oz));
                if (!st.isAir()) {
                    BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, st);
                    for (int i = 0, n = 8 + 10 * q; i < n; i++) {
                        double a = rnd.nextDouble() * Math.PI * 2.0D, d = rnd.nextDouble() * 2.5D;
                        mc.level.addParticle(dust, g.ox + Math.cos(a) * d, g.oy + 0.2D, g.oz + Math.sin(a) * d,
                                Math.cos(a) * 0.6D, 0.5D + rnd.nextDouble() * 0.6D, Math.sin(a) * 0.6D);
                    }
                }
            }
            if (g.local) { g.shake = Math.max(g.shake, 1.4f); g.flash = Math.max(g.flash, 0.3f); }
            play(SoundEvents.GENERIC_EXPLODE, g.ox, g.oy + 0.5D, g.oz, 0.7f, 0.55f);
            play(SoundEvents.TRIDENT_RIPTIDE_3, g.ox, g.oy + 1.0D, g.oz, 1.3f, 0.8f);
            play(SoundEvents.BELL_RESONATE, g.ox, g.oy + 1.0D, g.oz, 1.0f, 1.6f);
        }
        if (age > LAUNCH && age < PEAK) {
            // the climb: sparks falling from the feet, motes winding up the pillar after them
            for (int i = 0, n = 1 + q; i < n; i++) {
                add(g, new Bit(SPARK, eye.x + (rnd.nextDouble() - 0.5D) * 0.6D, feet, eye.z + (rnd.nextDouble() - 0.5D) * 0.6D,
                        (rnd.nextFloat() - 0.5f) * 0.12f, -0.25f - rnd.nextFloat() * 0.35f, (rnd.nextFloat() - 0.5f) * 0.12f, 0.8f, age, 14 + rnd.nextInt(8), 0f));
            }
            for (int k = 0; k < 2; k++) {
                double a = age * 0.55D + k * Math.PI, rr = 1.7D;
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                add(g, new Bit(EMBER, g.ox + ca * rr, feet - 1.0D + rnd.nextDouble() * 2.0D, g.oz + sa * rr,
                        -sa * 0.09f, 0.06f, ca * 0.09f, 0.4f + rnd.nextFloat() * 0.2f, age, 22 + rnd.nextInt(8), 0f));
            }
        }
        if (age == PEAK) {
            // the top: a ring of light and a chord, and the sky holds its breath
            add(g, new Bit(FLASH, eye.x, eye.y - 0.4D, eye.z, 0f, 0f, 0f, 8f, age, 10, 0f));
            add(g, new Bit(RING, eye.x, eye.y - 0.4D, eye.z, 0f, 0f, 0f, 18f, age, 16, 0f));
            play(SoundEvents.AMETHYST_BLOCK_CHIME, eye.x, eye.y, eye.z, 1.6f, 0.5f);
            play(SoundEvents.BELL_RESONATE, eye.x, eye.y, eye.z, 1.0f, 1.25f);
            if (g.local) g.shake = Math.max(g.shake, 0.5f);
        }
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

    // ---------------------------------------------------------------- Alt

    /** How long Alt is held to open the Gate, in client ticks (a stray tap does nothing). */
    private static final int HOLD_TICKS = 10;
    private static int altHeld;
    private static boolean altFired;

    /** A tap of Alt: while a Gate of your own waits, it unleashes the swords. */
    public static void onAlt(Minecraft mc) {
        if (localGate != null && !localGate.light) command();
    }

    /** Every client tick: holding Alt for half a second in Atlas armor opens the Gate of Babylon (once per hold). */
    public static void holdAlt(Minecraft mc) {
        // the other abilities (chosen in the menu's Config tab) have their own Alt handling
        com.trueoneabove.client.ability.AbilityClient.input(mc);
        if (com.trueoneabove.client.ability.AbilityClient.selected() != com.trueoneabove.ability.Ability.GATE) {
            altHeld = 0;
            altFired = false;
            return;
        }
        if (mc.player == null || mc.screen != null || localGate != null || !ClientEvents.GATE_KEY.isDown()) {
            altHeld = 0;
            if (!ClientEvents.GATE_KEY.isDown()) altFired = false;
            return;
        }
        if (altFired || Armor.atlasPieces(mc.player) <= 0) return;
        if (++altHeld >= HOLD_TICKS) {
            altFired = true;
            altHeld = 0;
            TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.GateCast());
        }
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

    /**
     * God Wand's sword art (textures/fx/gw_swords.png, 1024 px): the three big swords for the ones near the camera, the
     * six slim ones for the far, and its four light-swords as the glow. Each row is u0, v0, u1, v1 in pixels.
     */
    private static final float[][] GW_BIG = {{7, 259, 185, 977}, {199, 259, 377, 977}, {391, 259, 569, 977}};
    private static final float[][] GW_SLIM = {{17, 3, 47, 246}, {76, 2, 116, 246}, {144, 4, 177, 245},
            {212, 3, 236, 247}, {268, 3, 308, 246}, {338, 4, 366, 245}};
    private static final float[][] GW_LIGHT = {{780, 5, 820, 246}, {841, 5, 887, 246}, {901, 5, 955, 246}, {962, 5, 1022, 246}};
    /** The additive buffer for the swords' glow (set each frame in render). */
    private static VertexConsumer swordAdd;

    /**
     * One sword, tip along (dx, dy, dz), centred on (cx, cy, cz) relative to the camera (it sits at the origin here):
     * God Wand's sword art as a sprite turned across the blade to face the camera (the big art up close, the slim
     * one further off), then its glow, and a streak when it flies. Sprites cost two triangles a sword, where the 3D
     * model cost hundreds: this is what keeps a wall of thousands of swords cheap on a phone.
     */
    private static void weapon(VertexConsumer blade, VertexConsumer add, Matrix4f m, Matrix3f nm,
                               float cx, float cy, float cz, float dx, float dy, float dz, float len, int variant,
                               float glow, float trail) {
        float d2 = cx * cx + cy * cy + cz * cz, near = len * 14f;
        // across the blade, facing the camera
        float sx = dy * -cz - dz * -cy, sy = dz * -cx - dx * -cz, sz = dx * -cy - dy * -cx;
        float sl = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1.0E-4f) { sx = rx; sy = ry; sz = rz; } else { sx /= sl; sy /= sl; sz /= sl; }
        float[] cell = d2 < near * near ? GW_BIG[variant % 3] : GW_SLIM[variant % 6];
        float aspect = (cell[2] - cell[0]) / (cell[3] - cell[1]);
        float u0 = (cell[0] + 0.5f) * T, v0 = (cell[1] + 0.5f) * T, u1 = (cell[2] - 0.5f) * T, v1 = (cell[3] - 0.5f) * T;
        // the face's normal: s x d
        float nx = sy * dz - sz * dy, ny = sz * dx - sx * dz, nz = sx * dy - sy * dx;
        if (nx * -cx + ny * -cy + nz * -cz < 0f) { nx = -nx; ny = -ny; nz = -nz; }
        float hw = len * aspect * 0.5f, hl = len * 0.5f;
        float ax = sx * hw, ay = sy * hw, az = sz * hw, bx = dx * hl, by = dy * hl, bz = dz * hl;
        bladeVertex(blade, m, nm, cx - ax - bx, cy - ay - by, cz - az - bz, u0, v1, nx, ny, nz);
        bladeVertex(blade, m, nm, cx + ax - bx, cy + ay - by, cz + az - bz, u1, v1, nx, ny, nz);
        bladeVertex(blade, m, nm, cx + ax + bx, cy + ay + by, cz + az + bz, u1, v0, nx, ny, nz);
        bladeVertex(blade, m, nm, cx - ax + bx, cy - ay + by, cz - az + bz, u0, v0, nx, ny, nz);
        if (glow > 0.01f && swordAdd != null) {
            float[] g = GW_LIGHT[variant & 3];
            float gw = len * 0.5f * 1.08f * (g[2] - g[0]) / (g[3] - g[1]) * 1.8f, gl = len * 0.5f * 1.08f;
            quad(swordAdd, m, cx, cy, cz, sx * gw, sy * gw, sz * gw, dx * gl, dy * gl, dz * gl,
                    (g[0] + 0.5f) * T, (g[1] + 0.5f) * T, (g[2] - 0.5f) * T, (g[3] - 0.5f) * T, 1f, 0.95f, 0.82f, glow);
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
        VertexConsumer blade = buf.getBuffer(FxRenderTypes.GW_BLADE);
        swordAdd = buf.getBuffer(FxRenderTypes.GW_SWORD_ADD);
        VertexConsumer smoke = buf.getBuffer(FxRenderTypes.GATE_SMOKE);
        VertexConsumer solid = buf.getBuffer(FxRenderTypes.CORE);
        // the far gates are drawn no further off than this (nearer and smaller in proportion past it, which looks the
        // same), so the view's far limit never cuts them off, whatever the render distance
        farReach = Mth.clamp(Minecraft.getInstance().options.renderDistance().get() * 24f, 96f, 480f);
        for (G g : GATES.values()) draw(g, m, nm, add, blade, smoke, solid, c, pt);
        swordAdd = null;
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
                // it reaches up past the caster as they climb, and swells at the launch
                float h = (float) lift(Math.min(age, PEAK)) + 14f;
                if (age >= LAUNCH) k *= 1f + 0.9f * (float) Math.exp(-(age - LAUNCH) / 6f);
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

        // 1b. the sigil under the caster's feet: it wakes as the light gathers, flares at the launch, then fades
        float sig = Fx.smooth((age - 4f) / 20f) * (1f - Fx.smooth((age - LAUNCH - 6f) / 30f)) * alive;
        if (sig > 0.01f) {
            float[] sp = {(float) (g.ox - c.x), (float) (g.oy + 0.07D - c.y), (float) (g.oz - c.z)};
            float burst = age >= LAUNCH ? (float) Math.exp(-(age - LAUNCH) / 5f) : 0f;
            float spin = 0.02f * age + 0.0009f * age * age;
            GateGiant.flatQuad(add, m, sp, 4.5f + 2.5f * sig + 3f * burst, spin, DIAL_U0, DIAL_V0, DIAL_U1, DIAL_V1,
                    1f, 0.95f, 0.8f, 0.8f * sig + 0.2f * burst);
            GateGiant.flatQuad(add, m, sp, 7f + 6f * burst, -spin * 0.6f, GLOW_U, GLOW_V, GLOW_U + C128, GLOW_V + C128,
                    1f, 0.88f, 0.62f, 0.35f * sig + 0.5f * burst);
        }

        // 2. a soft golden aura around the caster
        Vec3 ce = casterEye(g, pt);
        float cpx = (float) (ce.x - c.x), cpy = (float) (ce.y - 0.6D - c.y), cpz = (float) (ce.z - c.z);
        billboard(add, m, cpx, cpy, cpz, 2.6f * alive, GLOW_U, GLOW_V, GLOW_U + C128, GLOW_V + C128, 1f, 0.92f, 0.74f, 0.3f * alive);

        // 3. the gates
        for (Portal p : g.portals) {
            float o = oAge - p.open;
            // light gathers into the spot for a few ticks before it opens
            if (o < -GATHER || alive < 0.01f) continue;
            float px = (float) (p.x - c.x), py = (float) (p.y - c.y), pz = (float) (p.z - c.z);
            if (px * lx + py * ly + pz * lz < -p.size * 4f) continue;
            double nx = tgt.x - p.x, ny = tgt.y - p.y, nz = tgt.z - p.z;
            double nl = Math.sqrt(nx * nx + ny * ny + nz * nz) + 1.0E-6D;
            nx /= nl; ny /= nl; nz /= nl;
            // the gate faces the opponent: a = n x up, b = a x n
            float ax = (float) -nz, az = (float) nx, al = Mth.sqrt(ax * ax + az * az);
            if (al < 1.0E-4f) { ax = 1f; az = 0f; } else { ax /= al; az /= al; }
            float bx = (float) (0f * nz - az * ny), by = (float) (az * nx - ax * nz), bz = (float) (ax * ny - 0f * nx);
            float d2 = px * px + py * py + pz * pz;
            if (o < 0f) {
                // the gathering: a ring of light closing in on the spot, and a point of light brightening in it
                float u = 1f + o / GATHER, gs = p.size * (1f + 2.4f * (1f - Fx.easeOutCubic(u)));
                quad(add, m, px, py, pz, ax * gs, 0f, az * gs, bx * gs, by * gs, bz * gs,
                        RING_U, GLOW_V, RING_U + C128, GLOW_V + C128, 1f, 0.96f, 0.84f, 0.65f * u * alive);
                billboard(add, m, px, py, pz, 0.2f + p.size * 0.9f * u, FLARE_U, GLOW_V, FLARE_U + C128, GLOW_V + C128,
                        1f, 0.99f, 0.95f, u * alive);
                continue;
            }
            float k = Fx.easeOutBack(Fx.clamp01(o / 12f)) * alive;
            if (k < 0.01f) continue;
            float s = p.size * k;
            int fr = ((int) (wallAge * 0.6f) + p.frame) & 15;
            quad(add, m, px, py, pz, ax * s, 0f, az * s, bx * s, by * s, bz * s,
                    frameU(fr), frameV(fr), frameU(fr) + C128, frameV(fr) + C128, 1f, 0.98f, 0.92f, 0.95f);
            if (d2 < 160f * 160f) {
                billboard(add, m, px, py, pz, s * 2.3f, GLOW_U, GLOW_V, GLOW_U + C128, GLOW_V + C128, 1f, 0.88f, 0.66f, 0.2f);
            }
            if (o < 14f) {
                // as it opens: a shockwave of light rolling out across its face
                float e = o / 14f, ws = p.size * (1f + 2.8f * Fx.easeOutCubic(e));
                quad(add, m, px, py, pz, ax * ws, 0f, az * ws, bx * ws, by * ws, bz * ws,
                        RING_U, GLOW_V, RING_U + C128, GLOW_V + C128, 1f, 0.97f, 0.88f, 0.85f * (1f - e) * alive);
            }
            if (d2 < 110f * 110f) {
                // a ring of runes turning round the gate (each its own way and pace; whirling as it opens, then
                // slowing), and a thin ring of light breathing just outside its rim
                float whirl = 4.5f * (1f - (float) Math.exp(-o / 6f));
                float rot = (wallAge * 0.025f + p.frame + whirl) * ((p.frame & 1) == 0 ? 1f : -0.8f), cr = Mth.cos(rot), sr = Mth.sin(rot);
                float s2 = s * 1.42f;
                quad(add, m, px, py, pz, (ax * cr + bx * sr) * s2, by * sr * s2, (az * cr + bz * sr) * s2,
                        (bx * cr - ax * sr) * s2, by * cr * s2, (bz * cr - az * sr) * s2,
                        DIAL_U0, DIAL_V0, DIAL_U1, DIAL_V1, 1f, 0.93f, 0.74f, 0.5f * k);
                float br = s * (1.16f + 0.05f * Mth.sin(wallAge * 0.2f + p.frame));
                quad(add, m, px, py, pz, ax * br, 0f, az * br, bx * br, by * br, bz * br,
                        RING_U, GLOW_V, RING_U + C128, GLOW_V + C128, 1f, 0.9f, 0.62f, 0.35f * k);
            }
            float fired = age - p.lastFire;
            if (fired >= 0f && fired < 9f && d2 < 150f * 150f) {
                // a ripple runs out across the gate each time it fires
                float e = fired / 9f, rs = s * (1f + 1.4f * Fx.easeOutCubic(e));
                quad(add, m, px, py, pz, ax * rs, 0f, az * rs, bx * rs, by * rs, bz * rs,
                        RING_U, GLOW_V, RING_U + C128, GLOW_V + C128, 1f, 0.95f, 0.8f, 0.7f * (1f - e));
            }
            // the next blade: it slides out of the gate tip first, white-hot, cooling to gold (the first one slowly,
            // the reloads quickly), with a bright ripple where it comes through
            float first = o - 4f, reload = age - p.lastFire - RELOAD;
            if (age < FINALE && first >= 0f && reload >= 0f && alive > 0.5f && d2 < 150f * 150f) {
                float e = Math.min(first / EMERGE_FIRST, reload / EMERGE), ee = Fx.easeOutCubic(e);
                float len = 2.6f * p.bladeSize, shown = len * (0.3f + 0.7f * ee), off = 0.62f * len * ee - shown * 0.5f;
                weapon(blade, add, m, nm, px + (float) nx * off, py + (float) ny * off, pz + (float) nz * off,
                        (float) nx, (float) ny, (float) nz, shown, p.variant, Math.min(1f, (0.5f + 0.9f * (1f - ee)) * k), 0f);
                if (e < 1f) {
                    float big = first < EMERGE_FIRST ? 1f : 0.55f, rs = s * (0.4f + 0.9f * ee);
                    quad(add, m, px, py, pz, ax * rs, 0f, az * rs, bx * rs, by * rs, bz * rs,
                            RING_U, GLOW_V, RING_U + C128, GLOW_V + C128, 1f, 0.98f, 0.92f, 0.8f * (1f - e) * big);
                    billboard(add, m, px + (float) nx * 0.62f * len * ee, py + (float) ny * 0.62f * len * ee, pz + (float) nz * 0.62f * len * ee,
                            0.3f + len * 0.35f * (1f - e) * big, FLARE_U, GLOW_V, FLARE_U + C128, GLOW_V + C128, 1f, 0.99f, 0.95f, (1f - e) * big);
                }
            }
            if (o < 10f) {
                float f = 1f - o / 10f;
                billboard(add, m, px, py, pz, s * 3.4f * f + 0.4f, FLARE_U, GLOW_V, FLARE_U + C128, GLOW_V + C128, 1f, 0.99f, 0.95f, f);
            }
        }

        // 3b. the far gates, out to the horizon
        if (!g.light) drawFar(g, age, oAge, wallAge, alive, c, tgt, m, add);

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
            // fading: it sinks slowly into the ground as it dims and narrows
            float f = 1f - Fx.smoother((wallAge - s.fadeAt) / STUCK_FADE);
            if (f < 0.02f) continue;
            float full = 2.6f * s.size, len = full * (0.7f + 0.3f * f);
            float tipOff = full * 0.32f + full * 0.5f * (1f - f);
            float cx = (float) (s.x + s.dx * (tipOff - len * 0.5f) - c.x), cy = (float) (s.y + s.dy * (tipOff - len * 0.5f) - c.y),
                    cz = (float) (s.z + s.dz * (tipOff - len * 0.5f) - c.z);
            if (cx * lx + cy * ly + cz * lz < -len) continue;
            float pulse = 0.18f + 0.1f * Mth.sin(wallAge * 0.2f + s.born);
            weapon(blade, add, m, nm, cx, cy, cz, s.dx, s.dy, s.dz, len, s.variant, pulse * f, 0f);
        }

        // 5b. the ceiling of cloud and the wall of swords
        if (!g.light) drawSky(g, wallAge, m, nm, add, blade, smoke, c, tgt);

        // 6. thousands of swords in rings round the caster
        if (!g.light) {
            drawRings(g, wallAge, pt, c, tgt, m, nm, add, blade);
            drawHalo(g, age, wallAge, pt, c, tgt, m, nm, add, blade);
        }

        // 6b. giant rings of light in the sky behind and above the caster
        if (!g.light) drawSigil(g, age, wallAge, alive, c, m, add);

        // 7a. swords swirling from the gates into the giant sword
        if (!g.light) drawSwirl(g, age, c, m, nm, add, blade);

        // 7b. the giant sword (it has its own life: it outlasts the Gate)
        if (!g.light) GateGiant.draw(g, age, pt, c, m, solid, add);
        for (int k = 0; k < Gate.RING && !g.light; k++) {
            G f = g.flank[k];
            if (f == null) continue;
            float tf = age - Gate.flankDelay(k);
            if (tf >= DROP_FROM - 6) GateGiant.draw(f, tf, pt, c, m, solid, add, false);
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

    // ---------------------------------------------------------------- the giant rings in the sky behind the caster

    /** Where the giant rings hang: how far behind the caster their middle is, how high above, how far they lean back (radians). */
    static final double SIGIL_BACK = 46.0D, SIGIL_UP = 44.0D, SIGIL_LEAN = 0.35D;
    /** Their middle (camera-relative) and the two axes across their face: u to the caster's right, v up (leaning back). */
    private static float sgx, sgy, sgz, sux, suz, svx, svy, svz;
    private static final float[] SA = new float[3], SB = new float[3];

    private static void sigilPoint(float r, float th, float[] out) {
        float co = Mth.cos(th) * r, si = Mth.sin(th) * r;
        out[0] = sgx + sux * co + svx * si; out[1] = sgy + svy * si; out[2] = sgz + suz * co + svz * si;
    }

    /** A ring of light, radius r, drawn round from angle a0 through sweep (0..1) of a whole turn, in seg pieces a turn. */
    private static void sigilArc(VertexConsumer add, Matrix4f m, float r, float a0, float sweep, int seg, float w,
                                 float cr, float cg, float cb, float a) {
        if (sweep <= 0f || a < 0.005f) return;
        float step = 6.2832f / seg, end = 6.2832f * Math.min(1f, sweep);
        for (float t = 0f; t < end; t += step) {
            sigilPoint(r, a0 + t, SA);
            sigilPoint(r, a0 + Math.min(end, t + step), SB);
            GateGiant.ribbon(add, m, SA, SB, w, cr, cg, cb, a);
        }
    }

    /**
     * Giant rings of golden-white light standing in the sky behind and above the caster, facing the way they face: a
     * sun in the middle, a bright inner ring, a turning ring of runes, a double ring edged with ticks and joined to the
     * middle by spokes, and a wide faint ring set with stars. Just after the bang each draws itself round from the top
     * with a comet of light at its head, growing to size, the inner first; they flare when every gate fires at once,
     * and go out with the Gate.
     */
    private static void drawSigil(G g, float age, float wallAge, float alive, Vec3 c, Matrix4f m, VertexConsumer add) {
        float at = BANG + 4f;
        if (age < at || alive < 0.01f) return;
        double cl = Math.cos(SIGIL_LEAN), sl = Math.sin(SIGIL_LEAN);
        sgx = (float) (g.ox - g.fx * SIGIL_BACK - c.x);
        sgy = (float) (g.oy + RISE + SIGIL_UP - c.y);
        sgz = (float) (g.oz - g.fz * SIGIL_BACK - c.z);
        if (sgx * lx + sgy * ly + sgz * lz < -70f) return;
        sux = -g.fz; suz = g.fx;
        svx = (float) (-g.fx * sl); svy = (float) cl; svz = (float) (-g.fz * sl);
        float fire = age >= ALL_AT_ONCE ? (float) Math.exp(-(age - ALL_AT_ONCE) / 8f) : 0f;
        float A = alive * (1f + 0.8f * fire) * (0.88f + 0.12f * Mth.sin(wallAge * 0.09f));
        int seg = q() == 0 ? 64 : 112;
        float top = 1.5708f;

        // the sun in the middle
        float sun = Fx.smooth((age - at) / 8f);
        billboard(add, m, sgx, sgy, sgz, 9f * sun, FLARE_U, GLOW_V, FLARE_U + C128, GLOW_V + C128, 1f, 0.98f, 0.92f, 0.9f * A * sun);
        billboard(add, m, sgx, sgy, sgz, 30f * sun, GLOW_U, GLOW_V, GLOW_U + C128, GLOW_V + C128, 1f, 0.9f, 0.7f, 0.2f * A * sun);

        for (int i = 0; i < 4; i++) {
            float u = (age - (at + 5f * i)) / 16f;
            if (u <= 0f) continue;
            float sweep = Fx.easeOutCubic(u), grow = 0.55f + 0.45f * Fx.easeOutBack(u);
            // a flash as each ring closes
            float done = u - 1f, boost = 1f + 1.2f * (float) Math.exp(-Math.abs(done * 16f) / 5f);
            float a = A * boost;
            float a0 = top + (i == 2 ? -wallAge * 0.004f : i == 3 ? wallAge * 0.0025f : 0f);
            float head = -1f;
            switch (i) {
                case 0 -> {
                    float r = 16f * grow;
                    sigilArc(add, m, r, a0, sweep, seg, 0.8f, 1f, 0.98f, 0.92f, 0.95f * a);
                    sigilArc(add, m, r, a0, sweep, seg / 2, 3.2f, 1f, 0.9f, 0.7f, 0.18f * a);
                    head = r;
                }
                case 1 -> {
                    // the ring of runes (its runes at 94% of the sprite's half-width), and a fine line round it
                    float r = 27f * grow, hs = r / 0.94f, rot = -wallAge * 0.006f, co = Mth.cos(rot), si = Mth.sin(rot);
                    float ax = (sux * co + svx * si) * hs, ay = svy * si * hs, az = (suz * co + svz * si) * hs;
                    float bx = (svx * co - sux * si) * hs, by = svy * co * hs, bz = (svz * co - suz * si) * hs;
                    quad(add, m, sgx, sgy, sgz, ax, ay, az, bx, by, bz, DIAL_U0, DIAL_V0, DIAL_U1, DIAL_V1, 1f, 0.95f, 0.82f, 0.8f * a * sweep);
                    sigilArc(add, m, r * 1.07f, a0, sweep, seg, 0.35f, 1f, 0.95f, 0.85f, 0.7f * a);
                    head = r * 1.07f;
                }
                case 2 -> {
                    float r = 38f * grow;
                    sigilArc(add, m, r, a0, sweep, seg, 0.4f, 1f, 0.97f, 0.9f, 0.8f * a);
                    sigilArc(add, m, r + 2.5f * grow, a0, sweep, seg, 0.4f, 1f, 0.97f, 0.9f, 0.8f * a);
                    // ticks round the outside, spokes to the middle
                    for (int k = 0; k < 36 && k < 36f * sweep; k++) {
                        float th = a0 + 6.2832f * k / 36f, len = (k % 3 == 0 ? 3.2f : 1.8f) * grow;
                        sigilPoint(r + 3.2f * grow, th, SA);
                        sigilPoint(r + 3.2f * grow + len, th, SB);
                        GateGiant.ribbon(add, m, SA, SB, 0.3f, 1f, 0.95f, 0.85f, 0.75f * a);
                    }
                    for (int k = 0; k < 12 && k < 12f * sweep; k++) {
                        float th = a0 + 6.2832f * (k + 0.5f) / 12f;
                        sigilPoint(17f * grow, th, SA);
                        sigilPoint(r - 1f, th, SB);
                        GateGiant.ribbon(add, m, SA, SB, 0.3f, 1f, 0.93f, 0.8f, 0.28f * a);
                    }
                    head = r;
                }
                default -> {
                    float r = 56f * grow;
                    sigilArc(add, m, r, a0, sweep, seg, 0.6f, 1f, 0.96f, 0.88f, 0.55f * a);
                    sigilArc(add, m, r, a0, sweep, seg / 2, 4f, 1f, 0.88f, 0.66f, 0.07f * a);
                    for (int k = 0; k < 8 && k < 8f * sweep; k++) {
                        sigilPoint(r, a0 + 6.2832f * k / 8f, SA);
                        float tw = 0.75f + 0.25f * Mth.sin(wallAge * 0.3f + k * 1.7f);
                        billboard(add, m, SA[0], SA[1], SA[2], 3.6f * tw, FLARE_U, GLOW_V, FLARE_U + C128, GLOW_V + C128, 1f, 0.98f, 0.92f, 0.85f * a);
                    }
                    head = r;
                }
            }
            if (sweep < 0.999f && head > 0f) {
                // the comet drawing it round
                sigilPoint(head, a0 + 6.2832f * sweep, SA);
                billboard(add, m, SA[0], SA[1], SA[2], 4.5f, FLARE_U, GLOW_V, FLARE_U + C128, GLOW_V + C128, 1f, 0.99f, 0.95f, (1f - sweep) * alive);
                billboard(add, m, SA[0], SA[1], SA[2], 9f, GLOW_U, GLOW_V, GLOW_U + C128, GLOW_V + C128, 1f, 0.9f, 0.7f, 0.3f * (1f - sweep) * alive);
            }
        }
    }

    /** See render(): the farthest the far gates are drawn (they're drawn nearer and smaller in proportion past it). */
    private static float farReach = 192f;

    /** The far gates (see buildFar): opening in a wave out to the horizon, flaring when every gate fires at once. */
    private static void drawFar(G g, float age, float oAge, float wallAge, float alive, Vec3 c, Vec3 tgt, Matrix4f m, VertexConsumer add) {
        int n = g.farOpen.length;
        if (n == 0 || alive < 0.01f) return;
        for (int i = 0; i < n; i++) {
            float o = oAge - g.farOpen[i];
            if (o < 0f) continue;
            float k = Fx.easeOutBack(Fx.clamp01(o / 14f)) * alive;
            if (k < 0.01f) continue;
            int b = i * 6;
            double wx = g.ox + g.far[b], wy = g.oy + g.far[b + 1], wz = g.oz + g.far[b + 2];
            float px = (float) (wx - c.x), py = (float) (wy - c.y), pz = (float) (wz - c.z);
            float size = g.far[b + 3];
            if (px * lx + py * ly + pz * lz < -size) continue;
            float d = Mth.sqrt(px * px + py * py + pz * pz);
            // past the reach: nearer and smaller in proportion (the same on screen), never cut off by the far limit
            float sc = d > farReach ? farReach / d : 1f;
            px *= sc; py *= sc; pz *= sc;
            double nx = tgt.x - wx, ny = tgt.y - wy, nz = tgt.z - wz, nl = Math.sqrt(nx * nx + ny * ny + nz * nz) + 1.0E-6D;
            nx /= nl; ny /= nl; nz /= nl;
            float ax = (float) -nz, az = (float) nx, al = Mth.sqrt(ax * ax + az * az);
            if (al < 1.0E-4f) { ax = 1f; az = 0f; } else { ax /= al; az /= al; }
            float bx = (float) (-az * ny), by = (float) (az * nx - ax * nz), bz = (float) (ax * ny);
            float v = g.far[b + 4];
            // every gate fires at once: a flash runs out across the sky to the horizon
            float fireAt = ALL_AT_ONCE + 24f * v;
            float fire = age >= fireAt ? (float) Math.exp(-(age - fireAt) / 6f) : 0f;
            float s = size * k * sc;
            int fr = ((int) (wallAge * 0.6f) + (int) g.far[b + 5]) & 15;
            // a little dimmer and warmer the further out, as if through more air
            quad(add, m, px, py, pz, ax * s, 0f, az * s, bx * s, by * s, bz * s, frameU(fr), frameV(fr), frameU(fr) + C128, frameV(fr) + C128,
                    1f, 0.96f - 0.08f * v, 0.88f - 0.16f * v, Math.min(1f, (0.92f - 0.3f * v) * (1f + 0.8f * fire)));
            float flare = Math.max(fire, o < 12f ? 1f - o / 12f : 0f);
            if (flare > 0.02f) billboard(add, m, px, py, pz, s * 3f * flare, FLARE_U, GLOW_V, FLARE_U + C128, GLOW_V + C128, 1f, 0.98f, 0.9f, flare);
            // only the big ones glow (hundreds of glows across the sky would wash it out)
            if (size > d * 0.035f) billboard(add, m, px, py, pz, s * 2.2f, GLOW_U, GLOW_V, GLOW_U + C128, GLOW_V + C128, 1f, 0.86f, 0.62f, 0.14f * k);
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
            // the middle appears first and it spreads outward; each sword comes out of its own small golden ripple,
            // tip first, white-hot, cooling to gold
            float u = (age - (88f + g.wall[i * 4 + 3] * 90f)) / 12f;
            if (u < 0f) continue;
            float k = Fx.easeOutCubic(u);
            float cx = (float) (g.wall[i * 4] - c.x), cy = (float) (g.wall[i * 4 + 1] + Mth.sin(age * 0.05f + i) * 0.25f - c.y), cz = (float) (g.wall[i * 4 + 2] - c.z);
            if (cx * lx + cy * ly + cz * lz < -4f) continue;
            double dx = tgt.x - g.wall[i * 4], dy = tgt.y - g.wall[i * 4 + 1], dz = tgt.z - g.wall[i * 4 + 2];
            double dl = Math.sqrt(dx * dx + dy * dy + dz * dz) + 1.0E-6D;
            float fx = (float) (dx / dl), fy = (float) (dy / dl), fz = (float) (dz / dl);
            // the ripple sits where the hilt will be; the blade grows out of it
            float full = 6.4f, shown = full * (0.2f + 0.8f * k), off = -full * 0.5f + shown * 0.5f;
            weapon(blade, add, m, nm, cx + fx * off, cy + fy * off, cz + fz * off, fx, fy, fz, shown, (i * 5) & 7,
                    0.4f + 0.6f * (1f - k), 0f);
            if (u < 1f) {
                float hx = cx - fx * full * 0.5f, hy = cy - fy * full * 0.5f, hz = cz - fz * full * 0.5f;
                // across the blade: a = f x up, b = a x f
                float ax = -fz, az = fx, al = Mth.sqrt(ax * ax + az * az);
                if (al < 1.0E-4f) { ax = 1f; az = 0f; } else { ax /= al; az /= al; }
                float bx = -az * fy, by = az * fx - ax * fz, bz = ax * fy;
                float rs = 0.8f + 1.8f * k;
                quad(add, m, hx, hy, hz, ax * rs, 0f, az * rs, bx * rs, by * rs, bz * rs,
                        RING_U, GLOW_V, RING_U + C128, GLOW_V + C128, 1f, 0.96f, 0.84f, 0.85f * (1f - u));
                billboard(add, m, cx + fx * (off + shown * 0.5f), cy + fy * (off + shown * 0.5f), cz + fz * (off + shown * 0.5f),
                        0.5f + 2.2f * (1f - u), FLARE_U, GLOW_V, FLARE_U + C128, GLOW_V + C128, 1f, 0.99f, 0.95f, 1f - u);
            }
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
                // white-hot while the rings form, cooling to gold
                weapon(blade, add, m, nm, px, py, pz, tx, ty, tz, len, (j + i + variantShift) & 7,
                        Math.max((j & 3) == 0 ? 0.35f * k : 0f, 0.8f * (1f - grow) * out), 0f);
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

    private static final double[] HP = new double[3];

    /**
     * The giant ring: it closes round the caster as the gates burst open (a front sweeping from behind them round
     * both sides to meet in front), turns slowly, every blade slanted at the opponent, and breaks into the swirl.
     */
    private static void drawHalo(G g, float age, float wallAge, float pt, Vec3 c, Vec3 tgt, Matrix4f m, Matrix3f nm,
                                 VertexConsumer add, VertexConsumer blade) {
        if (g.haloR.length == 0 || age < BANG) return;
        float out = 1f - Fx.smooth((age - SWIRL_FROM) / 8f);
        if (out < 0.02f) return;
        float grow = Fx.smooth((age - BANG) / 50f);
        Vec3 ce = casterEye(g, pt);
        double cx = ce.x, cy = ce.y - 0.2D, cz = ce.z;
        float gx = (float) (tgt.x - c.x), gy = (float) (tgt.y - c.y), gz = (float) (tgt.z - c.z);
        for (int i = 0; i < g.haloR.length; i++) {
            int n = g.haloN[i];
            float dir = g.haloW[i] >= 0f ? 1f : -1f;
            for (int j = 0; j < n; j++) {
                haloPos(g, i, j, wallAge, cx, cy, cz, HP);
                // the sweep: from behind the caster (at the bang) round to in front of them 40 ticks later
                double ox = HP[0] - cx, oz = HP[2] - cz, ol = Math.sqrt(ox * ox + oz * oz) + 1.0E-6D;
                double back = -(ox * g.fx + oz * g.fz) / ol; // 1 behind, -1 in front
                float front = BANG + 40f * (float) (Math.acos(Mth.clamp(back, -1.0D, 1.0D)) / Math.PI);
                float born = Fx.smooth((age - front) / 6f), k = born * out;
                if (k < 0.03f) continue;
                // pulled in a little at first, out to full size
                float sc = 0.85f + 0.15f * grow;
                float px = (float) (cx + ox * sc - c.x), py = (float) (HP[1] - c.y), pz = (float) (cz + oz * sc - c.z);
                float len = g.haloLen[i] * k;
                if (px * lx + py * ly + pz * lz < -len) continue;
                float tx = (float) (-oz / ol) * dir * 0.18f, ty = 0f, tz = (float) (ox / ol) * dir * 0.18f;
                float ex = gx - px, ey = gy - py, ez = gz - pz, el = Mth.sqrt(ex * ex + ey * ey + ez * ez) + 1.0E-4f;
                tx += ex / el; ty += ey / el; tz += ez / el;
                float tl = Mth.sqrt(tx * tx + ty * ty + tz * tz) + 1.0E-4f;
                // white-hot as it appears, with a spark of light, cooling to gold
                float hot = 1f - born;
                weapon(blade, add, m, nm, px, py, pz, tx / tl, ty / tl, tz / tl, len, (i + j) & 7,
                        Math.max((j & 3) == 0 ? 0.3f * k : 0f, 0.9f * hot * out), 0f);
                if (hot > 0.04f) billboard(add, m, px, py, pz, 0.4f + g.haloLen[i] * 0.7f * hot, FLARE_U, GLOW_V, FLARE_U + C128, GLOW_V + C128,
                        1f, 0.99f, 0.95f, hot * out);
            }
        }
    }

    private static final double[] SW = new double[3];
    private static final float[] CP = new float[3], CQ = new float[3];

    /** How far the swirl has turned by story time t (radians, at radius 20: nearer the middle turns faster); it speeds up. */
    static float vortexSpin(float t) {
        float s = Mth.clamp((t - SWIRL_FROM) / VORTEX, 0f, 1.6f);
        return (t - SWIRL_FROM) * 0.085f * (1f + 0.8f * s);
    }

    /** How far the swirl has tightened by story time t: from its full width down to 58% of it as the sword forms. */
    static float vortexTight(float t) { return 1f - 0.42f * Fx.smooth((t - SWIRL_FROM) / VORTEX); }

    /**
     * A sword joining the swirl from (x, y, z) at story time age, bound for a random spot on the giant sword which it
     * reaches just as the sword forms there; null if it couldn't get there in time.
     */
    private static Swirl swirl(G g, double x, double y, double z, int age, RandomSource rnd, float size, int variant) {
        float L = GateGiant.L, hgt = rnd.nextFloat() * L * 0.96f;
        double dx = x - g.ax, dz = z - g.az;
        float join = Mth.clamp((float) Math.sqrt(dx * dx + dz * dz) / 3.5f + 14f, 18f, 48f) + rnd.nextFloat() * 8f;
        // the sword forms from the tip up, eased in and out: when it reaches hgt (the inverse of smoothstep)
        float f = hgt / L;
        float formed = FORGE_FROM + (FORGE_TO - FORGE_FROM) * (0.5f - Mth.sin((float) Math.asin(1.0D - 2.0D * f) / 3f));
        float c1 = Math.max(formed + rnd.nextFloat() * 3f, age + join + 14f);
        if (c1 > FORGE_TO + 2f) return null;
        float c0 = Math.max(c1 - 10f - rnd.nextFloat() * 6f, age + join);
        // a funnel: narrow at the tip, wide at the pommel, every sword at about the height it will join the sword
        float h = Mth.clamp(hgt + (rnd.nextFloat() - 0.5f) * 16f, -6f, L + 6f);
        float r = (9f + 30f * Mth.clamp(h / L, 0f, 1f)) * (0.75f + 0.5f * rnd.nextFloat());
        return new Swirl(x, y, z, age, join, r, h, rnd.nextFloat() * 6.2832f, c0, c1, hgt, 4f + rnd.nextFloat() * 10f, size, variant);
    }

    /** Where a swirling sword is at story time t (into SW): flying in, turning with the vortex, or spiralling into the sword. */
    private static void swirlPos(G g, Swirl s, float t) {
        double tip = GateGiant.tipY(g, t);
        float rr = s.r * vortexTight(t);
        double ang = s.ph + g.vdir * vortexSpin(t) / Math.sqrt(Math.max(4f, rr) / 20f);
        double ox = Math.cos(ang) * rr, oz = Math.sin(ang) * rr, oy = tip + s.h + 1.6D * Math.sin(ang * 2.0D + s.ph);
        if (t < s.born + s.join) {
            // flying in: from where it was to its moving place in the vortex, arcing up on the way
            float u = Fx.clamp01((t - s.born) / s.join), e = u * u * (3f - 2f * u);
            SW[0] = lerp(e, s.x, g.ax + ox);
            SW[1] = lerp(e, s.y, oy) + Math.sin(Math.PI * u) * s.arc;
            SW[2] = lerp(e, s.z, g.az + oz);
            return;
        }
        if (t >= s.c0) {
            // into the sword: spiralling in faster and faster to its spot as the sword forms there
            float v = Fx.clamp01((t - s.c0) / (s.c1 - s.c0)), e = v * v * (3f - 2f * v);
            double k = Math.pow(1.0D - e, 1.3D);
            ang += g.vdir * 2.2D * e;
            ox = Math.cos(ang) * rr * k;
            oz = Math.sin(ang) * rr * k;
            oy = lerp(e, oy, tip + s.hgt);
        }
        SW[0] = g.ax + ox; SW[1] = oy; SW[2] = g.az + oz;
    }

    private static void drawSwirl(G g, float age, Vec3 c, Matrix4f m, Matrix3f nm, VertexConsumer add, VertexConsumer blade) {
        if (g.swirl.isEmpty() || !g.finaleSet) return;
        // a Gate cut short: the swirl fades with it
        float gone = g.end >= 0 && !g.finaleHit ? 1f - Fx.smooth((ClientState.tick - g.end) / 12f) : 1f;
        if (gone < 0.02f) return;
        for (Swirl s : g.swirl) {
            if (age < s.born || age >= s.c1) continue;
            swirlPos(g, s, age);
            double x = SW[0], y = SW[1], z = SW[2];
            float cx = (float) (x - c.x), cy = (float) (y - c.y), cz = (float) (z - c.z);
            float len = 2.6f * s.size * gone;
            if (cx * lx + cy * ly + cz * lz < -len) continue;
            // nose first, along its path
            swirlPos(g, s, Math.min(s.c1 - 0.01f, age + 0.6f));
            float dx = (float) (SW[0] - x), dy = (float) (SW[1] - y), dz = (float) (SW[2] - z);
            float dl = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            if (dl < 1.0E-5f) continue;
            weapon(blade, add, m, nm, cx, cy, cz, dx / dl, dy / dl, dz / dl, len, s.variant, 0.6f, 4f * s.size);
        }
        // a column of light where the sword will be, brighter as the swirl tightens round it
        float vk = Fx.smooth((age - SWIRL_FROM - 10f) / 30f) * (1f - Fx.smooth((age - FORGE_TO) / 8f)) * gone;
        if (vk > 0.01f) {
            double tip = GateGiant.tipY(g, age);
            CP[0] = (float) (g.ax - c.x); CP[1] = (float) (tip - 4.0D - c.y); CP[2] = (float) (g.az - c.z);
            CQ[0] = CP[0]; CQ[1] = (float) (tip + GateGiant.L + 6.0D - c.y); CQ[2] = CP[2];
            GateGiant.ribbon(add, m, CP, CQ, 1.6f + 1.4f * vk, 1f, 0.96f, 0.84f, 0.4f * vk);
            GateGiant.ribbon(add, m, CP, CQ, 8f, 1f, 0.88f, 0.62f, 0.1f * vk);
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
        uniform("Ink", g.ink > 0.4f ? (g.inkInvert ? 2f : 1f) : 0f);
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
            // a reticle: what's in the middle is what they'll fly at
            float hk = Fx.smooth((g.held + pt - 50f) / 10f);
            if (hk > 0.02f) {
                int cxs = w / 2, cys = h / 2, ra = (int) (220 * hk), col = (ra << 24) | 0xFFF3D6;
                gg.fill(cxs - 7, cys, cxs - 2, cys + 1, col);
                gg.fill(cxs + 2, cys, cxs + 7, cys + 1, col);
                gg.fill(cxs, cys - 7, cxs + 1, cys - 2, col);
                gg.fill(cxs, cys + 2, cxs + 1, cys + 7, col);
            }
            String line1 = "Tap or right-click to unleash the swords";
            int left = Math.max(0, (g.waitMax - g.held + 19) / 20);
            String line2 = g.waitMax >= Gate.FOREVER ? "(or Alt)  -  they wait for you" : "(or Alt)  -  they fly on their own in " + left + "s";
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
        if (t < 0f || t >= (g.light ? g.lightLen : DURATION)) { camValid = false; return false; }
        Vec3 P = mc.player.getPosition(pt).add(0.0D, 1.5D, 0.0D);
        Vec3 Tt = targetNow(g, pt);
        shot(g, t, P, Tt, pt);
        if (g.holding) holdShot(g, mc, pt);
        overLand(g, mc, pt);
        keepSight(g, mc, t, pt);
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
        // look exactly at what the caster's eye ray hits: the middle of the screen is what the swords will go for
        Vec3 far = eye.add(look.scale(80.0D));
        BlockHitResult aim = mc.level.clip(new ClipContext(eye, far, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        Vec3 q = aim.getType() == HitResult.Type.BLOCK ? aim.getLocation() : far;
        double qx = q.x, qy = q.y, qz = q.z;
        // first, the wide (B4): the camera pulls far back from the caster to show the whole sky of gates
        double s = g.held + pt;
        double back = 3.0D + 80.0D * (1.0D - Math.exp(-s / 16.0D)) + 0.25D * s, k = 1.0D - Math.exp(-s / 20.0D);
        double cx = R.cx, cy = R.cy, cz = R.cz;
        double wx = R.ax - R.fx * 8.0D, wy = R.ay + 60.0D, wz = R.az - R.fz * 8.0D;
        double ox = cx + R.fx * back, oy = cy + 1.2D + 8.0D * k, oz = cz + R.fz * back;
        double lx2 = cx + (wx - cx) * k, ly2 = cy + 1.4D + (wy - cy - 1.4D) * k, lz2 = cz + (wz - cz) * k;
        // then home to the shoulder, to aim
        double u = g.waitMax > 60 ? homeEase((s - 36.0D) / 28.0D) : 1.0D;
        put(lerp(u, ox, px), lerp(u, oy, py), lerp(u, oz, pz), lerp(u, lx2, qx), lerp(u, ly2, qy), lerp(u, lz2, qz),
                Mth.lerp((float) u, 84f, 64f), 0f);
    }

    // ---------------------------------------------------------------- the shots
    //
    // After the God Wand mod's sword-rain cinematic (MIT): its cut list, its thrown-back and tumbling cameras, the
    // shot from inside the coil of swords, the sword coming down and the camera skimming away from the impact,
    // re-timed for this Gate's thirty-seven seconds and re-framed for its sizes (and kept within a phone's view).

    /** One shot: story ticks t0 to t1, its lens (times 70 degrees of view), and the camera's path through it. */
    private interface Path { void at(Rig r, double u, double t); }

    private record Cut(int t0, int t1, double lens, Path path) {}

    /** What the shots are framed on, worked out once a frame. */
    static final class Rig {
        G g;
        /** The hover point; the caster's eye and feet; the opponent's middle; where the last sword strikes. */
        double ax, ay, az, ex, ey, ez, cx, cy, cz, tx, ty, tz, px, py, pz;
        /** Facing (towards the opponent) and right, flat; from the strike towards the caster, flat. */
        double fx, fz, rx, rz, hx, hz;
        /** How far the opponent is (flat), and where the last sword of the ring comes down. */
        double dist, f2x, f2z;
        Entity target;
    }

    private static final Rig R = new Rig();
    /** The moments the cuts land on. */
    static final int BANG = 85, TUMBLE = 203;
    static final int[] STABS = {266, 273, 279, 284, 288, 291, 294, 296};

    private static double ease(double u) { u = Mth.clamp(u, 0.0D, 1.0D); return u * u * (3.0D - 2.0D * u); }

    private static double thrown(double t, double from, double over) { return 1.0D - Math.pow(1.0D - Mth.clamp((t - from) / over, 0.0D, 1.0D), 3.0D); }

    private static double homeEase(double u) { u = Mth.clamp(u, 0.0D, 1.0D); return u * u * u * (u * (u * 6.0D - 15.0D) + 10.0D); }

    private static double hash01(int i, int salt) { double h = Math.sin(i * 12.9898D + salt * 78.233D) * 43758.5453D; return h - Math.floor(h); }

    private static void look(double px, double py, double pz, double qx, double qy, double qz) {
        camX = px; camY = py; camZ = pz; lookX = qx; lookY = qy; lookZ = qz;
    }

    /** Never lower than {@code clear} above the lower of the ground the caster rose from and the strike. */
    private static double above(double y, double clear) { return Math.max(y, Math.min(R.g.oy, R.py) + clear); }

    private static final Cut[] SHOTS = {
            // B1 the rise: a crane low by the caster's feet looking up as the light gathers, swinging round them
            // and climbing after them as they launch, the sky opening up behind them; a tilt that rights itself
            new Cut(RISE_FROM, PEAK, 0.9, (r, u, t) -> {
                double e = u * u * (3.0D - 2.0D * u), th = 0.55D + 2.0D * e, d = 5.5D + 6.5D * e;
                double dx = r.fx * Math.cos(th) + r.rx * Math.sin(th), dz = r.fz * Math.cos(th) + r.rz * Math.sin(th);
                double up = lift(t);
                look(r.cx + dx * d, r.g.oy + 1.6D + up * (0.3D + 0.55D * u) + 2.5D * u * u, r.cz + dz * d,
                        r.cx, r.cy + 1.0D + 0.4D * u, r.cz);
                camRoll = (float) (8.0D * (1.0D - e));
            }),
            // B2 the face, then thrown back by the bang as the gates burst open
            new Cut(PEAK, 110, 0.75, (r, u, t) -> {
                double s = Math.max(0.0D, t - (BANG - 1)), k = 1.0D - Math.exp(-s / 6.0D) + 0.015D * s;
                double slow = (Math.min(t, BANG) - PEAK) / (double) (BANG - PEAK), ah = 1.5D + 0.7D * slow + 15.0D * k;
                look(r.cx + r.fx * ah + r.rx * 0.1D, r.cy + 1.6D - 2.2D * k, r.cz + r.fz * ah + r.rz * 0.1D, r.cx, r.cy + 1.6D + 2.6D * k, r.cz);
            }),
            // B3 the wall opens
            new Cut(110, Gate.WAIT_AT + 1, 0.8, (r, u, t) -> {
                double wx = r.ax - r.fx * 8.0D, wy = r.ay + 34.0D, wz = r.az - r.fz * 8.0D;
                double ah = 9.0D + 2.0D * u, rt = 18.0D - 8.0D * u, lt = -10.0D - 4.0D * u;
                look(wx + r.fx * ah + r.rx * rt, wy - 7.0D + 2.0D * u, wz + r.fz * ah + r.rz * rt,
                        wx + r.rx * lt, wy - 5.0D + 1.5D * u, wz + r.rz * lt);
            }),
            // A1 the first volleys: close at the caster's side
            new Cut(150, 180, 0.8, (r, u, t) -> {
                double ah = 0.8D - 0.9D * u, rt = 3.4D + 0.8D * u;
                look(r.cx + r.fx * ah + r.rx * rt, r.cy + 1.3D + 0.3D * u, r.cz + r.fz * ah + r.rz * rt,
                        r.cx + r.fx * 0.6D, r.cy + 1.0D, r.cz + r.fz * 0.6D);
            }),
            // A2 from the ground, looking back up the river of swords; then thrown back, tumbling, as it lands
            new Cut(180, 225, 1.45, (r, u, t) -> {
                double ox = r.tx + (r.ax - r.tx) * 0.3D, oz = r.tz + (r.az - r.tz) * 0.3D;
                double gy = groundAt(ox, oz, r.ty - 1.0D) + 1.0D;
                double bx = r.ax - ox, bz = r.az - oz, bl = Math.max(1.0E-3D, Math.hypot(bx, bz));
                bx /= bl; bz /= bl;
                double s = t - TUMBLE;
                if (s <= 0.0D) { look(ox, gy, oz, r.ax, r.ay + 6.0D, r.az); return; }
                double k = 1.0D - Math.exp(-s / 5.0D), flip = ease(s / 22.0D) * Math.toRadians(40.0D);
                double px = ox - bx * 9.0D * k, py = gy + 1.6D * Math.sin(Math.PI * Math.min(1.0D, s / 22.0D)) + 0.5D * k, pz = oz - bz * 9.0D * k;
                look(px, py, pz, px - bx * Math.cos(flip) * 10.0D, py + Math.sin(flip) * 10.0D, pz - bz * Math.cos(flip) * 10.0D);
                camRoll = (float) (100.0D * ease(s / 22.0D));
            }),
            // A3 the scale: far out to the side, the caster tiny, the swords a river
            new Cut(225, 260, 1.05, (r, u, t) -> {
                double side = Mth.clamp(r.dist * 1.4D + 30.0D, 50.0D, 92.0D), along = 6.0D * u - 3.0D;
                double mx = r.ax + (r.tx - r.ax) * 0.5D, mz = r.az + (r.tz - r.az) * 0.5D;
                look(mx + r.fx * along - r.rx * side, r.ay + 10.0D, mz + r.fz * along - r.rz * side,
                        r.ax + (r.tx - r.ax) * 0.6D, (r.ay + r.ty) * 0.5D, r.az + (r.tz - r.az) * 0.6D);
            }),
            // A4 bristling: round the opponent as the swords hammer down on them (a punch in on every hit)
            new Cut(260, 300, 0.8, (r, u, t) -> {
                double punch = 0.0D;
                int last = -1;
                for (int i = 0; i < STABS.length; i++) {
                    if (t >= STABS[i]) { punch = Math.max(punch, Math.exp(-(t - STABS[i]) / 3.5D)); last = i; }
                }
                double h = r.target != null ? r.target.getBbHeight() : 1.8D, w = r.target != null ? r.target.getBbWidth() : 0.6D;
                double sz = Math.max(1.0D, h / 2.0D);
                double bx = r.tx, by = r.ty - h * 0.55D, bz = r.tz;
                double hx = r.ax - bx, hz = r.az - bz, hl = Math.max(1.0E-3D, Math.hypot(hx, hz));
                hx /= hl; hz /= hl;
                double a = -1.1D + 2.3D * ease(u), rad = (9.0D - 3.5D * u - 1.4D * punch) * sz;
                double dx = hx * Math.cos(a) + r.rx * Math.sin(a), dz = hz * Math.cos(a) + r.rz * Math.sin(a);
                double oy = above(by + (0.7D + 0.9D * Math.sin(u * Math.PI) - 0.4D * punch) * sz, 1.2D);
                double sx = 0.0D, sy = 0.0D, sz2 = 0.0D;
                if (sz > 1.5D && last >= 0) {
                    sx = (hash01(last, 91) - 0.5D) * 0.7D * w; sy = (hash01(last, 92) - 0.5D) * 0.6D * h; sz2 = (hash01(last, 93) - 0.5D) * 0.7D * w;
                }
                double f = Math.min(1.0D, punch * 1.5D + 0.5D);
                look(bx + dx * rad, oy, bz + dz * rad,
                        bx + sx * f - dx * 0.6D * punch, by + sy * f + (1.3D + 0.3D * punch) * sz, bz + sz2 * f - dz * 0.6D * punch);
            }),
            // A5 the wall firing: from past the opponent, looking back into it
            new Cut(300, 325, 1.0, (r, u, t) -> {
                double ah = r.dist + 26.0D - 10.0D * u;
                look(r.ax + r.fx * ah + r.rx * 8.0D, above(r.ay - 10.0D, 4.0D), r.az + r.fz * ah + r.rz * 8.0D,
                        r.ax - r.fx * 8.0D, r.ay + 16.0D, r.az - r.fz * 8.0D);
            }),
            // A6 the river of swords: low and wide under it
            new Cut(325, 350, 1.0, (r, u, t) -> {
                double sc = Mth.clamp(r.dist / 60.0D, 0.45D, 1.0D);
                double wx = r.ax - r.fx * 8.0D, wy = r.ay + 34.0D, wz = r.az - r.fz * 8.0D;
                double ah = (95.0D - 18.0D * u) * sc, rt = (-75.0D + 8.0D * u) * sc;
                look(wx + r.fx * ah + r.rx * rt, above(wy - 18.0D, 3.0D), wz + r.fz * ah + r.rz * rt,
                        wx + r.fx * 40.0D * sc, wy + 4.0D, wz + r.fz * 40.0D * sc);
            }),
            // the god's eye, turning slowly over the opponent
            new Cut(350, 410, 0.89, (r, u, t) -> {
                double s = ease(u), k = 0.12D * s, b = 3.0D + 9.0D * s;
                look(r.tx - r.fx * b + r.rx * 3.0D, r.ty + 26.0D + 8.0D * s, r.tz - r.fz * b + r.rz * 3.0D,
                        lerp(k, r.tx, r.ex), lerp(k, r.ty, r.ey), lerp(k, r.tz, r.ez));
                camRoll = (float) (12.0D - 24.0D * s);
            }),
            // the king: circling them, the Gate blazing behind
            new Cut(410, CAM_COIL - 12, 0.72, (r, u, t) -> {
                double s = ease(u), ang = -0.95D + 1.9D * s, ca = Math.cos(ang), sa = Math.sin(ang);
                double dx = r.fx * ca + r.rx * sa, dz = r.fz * ca + r.rz * sa;
                look(r.ex + dx * 7.5D, r.ey + 0.2D + 0.6D * s, r.ez + dz * 7.5D, r.ex - r.fx * 1.5D, r.ey + 0.3D, r.ez - r.fz * 1.5D);
            }),
            // everything at once, wide
            new Cut(CAM_COIL - 12, CAM_COIL, 1.06, (r, u, t) -> {
                double s = ease(u), mx = (r.ex + r.tx) * 0.5D, my = (r.ey + r.ty) * 0.5D, mz = (r.ez + r.tz) * 0.5D;
                double rt = 42.0D - 6.0D * s;
                look(mx + r.rx * rt - r.fx * 6.0D * s, my + 12.0D + 4.0D * s, mz + r.rz * rt - r.fz * 6.0D * s, mx, my + 4.0D, mz);
            }),
            // A7 under the swirl: below where the sword will hang, rising and turning, looking up as the swords gather
            new Cut(CAM_COIL, CAM_WIDE, 1.25, (r, u, t) -> coil(r, u, t, 0.0D, 14.0D, 2.5D)),
            // A8 the whole swirl, wide: a hundred blocks of swords turning over the opponent, all of it in frame
            new Cut(CAM_WIDE, CAM_RIDE, 1.0, (r, u, t) -> {
                double s = ease(u), tip = GateGiant.tipY(r.g, (float) t);
                double ang = Math.atan2(r.hz, r.hx) + 0.6D + r.g.vdir * 0.8D * s, rc = 112.0D - 14.0D * s;
                look(r.px + Math.cos(ang) * rc, above(tip + 30.0D + 12.0D * s, 12.0D), r.pz + Math.sin(ang) * rc,
                        r.px, tip + 44.0D, r.pz);
            }),
            // A9 riding round with it, just outside the narrow foot of the funnel, looking in and up as the swords
            // overtake the camera
            new Cut(CAM_RIDE, CAM_FORM, 1.2, (r, u, t) -> {
                double tip = GateGiant.tipY(r.g, (float) t), rc = 17.0D * vortexTight((float) t) + 20.0D;
                double ang = Math.atan2(r.hz, r.hx) - 0.9D + r.g.vdir * 0.045D * (t - CAM_RIDE);
                double oy = above(tip + 15.0D - 6.0D * u, 6.0D), ta = ang + r.g.vdir * 0.25D;
                look(r.px + Math.cos(ang) * rc, oy, r.pz + Math.sin(ang) * rc,
                        r.px + Math.cos(ta) * 4.0D, tip + 48.0D + 8.0D * u, r.pz + Math.sin(ta) * 4.0D);
                camRoll = (float) (-r.g.vdir * 8.0D);
            }),
            // A10 under the sword as it forms from the tip up, the swirl pouring into it
            new Cut(CAM_FORM, FORGE_TO, 1.25, (r, u, t) -> coil(r, u, t, 1.2D, 55.0D, 14.0D)),
            // F2 the sword comes down: from far off, rushing in under it
            new Cut(FORGE_TO, FINALE_HIT, 0.8, (r, u, t) -> {
                double m = ease((t - FORGE_TO) / 16.0D);
                double fx = r.px + r.hx * 60.0D + r.rx * 16.0D, fy = above(r.py + 12.0D, 12.0D), fz = r.pz + r.hz * 60.0D + r.rz * 16.0D;
                double nx = r.px + r.hx * 20.0D + r.rx * 4.0D, ny = above(r.py + 3.0D, 3.0D), nz = r.pz + r.hz * 20.0D + r.rz * 4.0D;
                look(lerp(m, fx, nx), lerp(m, fy, ny), lerp(m, fz, nz), r.px, GateGiant.tipY(r.g, (float) t) + 24.0D, r.pz);
                if (t > FINALE_HIT - 11) camRoll = (float) ((t - (FINALE_HIT - 11)) * 2.2D);
            }),
            // F3 the heavens split: in close as it strikes
            new Cut(FINALE_HIT, FINALE_HIT + 8, 0.85, (r, u, t) -> {
                double b = 28.0D - 3.0D * u;
                look(r.px + r.hx * b, above(r.py + 12.0D, 10.0D), r.pz + r.hz * b, r.px, r.py + 10.0D, r.pz);
            }),
            // F4 skimming the ground, thrown away from the impact, the sword standing in its crater
            new Cut(FINALE_HIT + 8, FINALE_HIT + 32, 1.1, (r, u, t) -> {
                double k = thrown(t, FINALE_HIT + 8, 22.0D), d = 10.0D + 70.0D * k + 8.0D * u, sw = 10.0D * Math.sin(u * Math.PI);
                look(r.px + r.hx * d + r.rx * sw, above(r.py, 8.0D), r.pz + r.hz * d + r.rz * sw, r.px, r.py + 40.0D + 30.0D * k, r.pz);
            }),
            // F5 looking up: the last sword of the ring hangs over the land
            new Cut(FINALE_HIT + 32, FINALE_HIT + 46, 1.2, (r, u, t) -> {
                look(r.px + r.hx * 24.0D - r.rx * 11.0D, above(r.py + 12.0D + 3.0D * u, 12.0D), r.pz + r.hz * 24.0D - r.rz * 11.0D,
                        r.f2x, r.py + 50.0D + 10.0D * u, r.f2z);
            }),
            // F5b the wave: pulling back and back as it lands
            new Cut(FINALE_HIT + 46, FINALE_HIT + 70, 1.15, (r, u, t) -> {
                double s = t - (FINALE_HIT + 46), e = 1.0D - Math.exp(-s / 9.0D), back = 10.0D + 80.0D * e + 0.6D * s;
                look(r.px + r.hx * back + r.rx * 8.0D, above(r.py, 8.0D), r.pz + r.hz * back + r.rz * 8.0D, r.px, r.py + 18.0D + 10.0D * e, r.pz);
            }),
    };

    /**
     * Under where the last sword hangs, on its axis: rising and turning, looking up (the swords spiral in high above,
     * and a level camera never sees them). turn0, the starting turn; pitch0, the starting look up (degrees); lift0,
     * the starting height above the ground.
     */
    private static void coil(Rig r, double u, double t, double turn0, double pitch0, double lift0) {
        double k = ease(u), tip = GateGiant.tipY(r.g, (float) t);
        double lift = Math.min(lift0 + (47.5D - lift0) * k * k, Math.max(2.5D, tip - r.py - 8.0D));
        double pitch = Math.toRadians(pitch0 + (89.0D - pitch0) * ease(Math.min(1.0D, u * 2.4D)));
        double turn = turn0 + 2.6D * u * u + 0.3D * u;
        double hx = r.hx * Math.cos(turn) - r.hz * Math.sin(turn), hz = r.hx * Math.sin(turn) + r.hz * Math.cos(turn);
        double oy = above(r.py + lift, 2.5D);
        look(r.px, oy, r.pz, r.px + hx * Math.cos(pitch) * 10.0D, oy + Math.sin(pitch) * 10.0D, r.pz + hz * Math.cos(pitch) * 10.0D);
    }

    /** When the shots end and the camera goes home to the caster's eyes (over the last second and a bit). */
    static final int HOME_FROM = FINALE_HIT + 70;

    private static void rig(G g, Vec3 P, Vec3 T, float pt) {
        Rig r = R;
        r.g = g;
        r.ax = g.ox; r.ay = g.oy + RISE; r.az = g.oz;
        r.ex = P.x; r.ey = P.y; r.ez = P.z;
        r.cx = P.x; r.cy = P.y - 1.5D; r.cz = P.z;
        r.tx = T.x; r.ty = T.y; r.tz = T.z;
        r.fx = g.fx; r.fz = g.fz; r.rx = -g.fz; r.rz = g.fx;
        if (g.finaleSet) {
            // glides from where it was framed before the spot was fixed, rather than jumping
            float k = Fx.smooth((ClientState.tick - g.finaleTick + pt) / 12f);
            r.px = lerp(k, g.mfx, g.ax); r.py = lerp(k, g.mfy, g.ay); r.pz = lerp(k, g.mfz, g.az);
        } else {
            r.px = T.x; r.py = groundAt(T.x, T.z, T.y - 1.0D); r.pz = T.z;
        }
        double hx = r.ax - r.px, hz = r.az - r.pz, hl = Math.hypot(hx, hz);
        if (hl < 1.0E-3D) { r.hx = -r.fx; r.hz = -r.fz; } else { r.hx = hx / hl; r.hz = hz / hl; }
        r.dist = Mth.clamp(Math.hypot(T.x - r.ax, T.z - r.az), 8.0D, 80.0D);
        double[] f2 = Gate.flankPoint(new Vec3(g.ox, g.oy, g.oz), new Vec3(r.px, r.py, r.pz), Gate.RING - 1);
        r.f2x = f2[0]; r.f2z = f2[1];
        Minecraft mc = Minecraft.getInstance();
        r.target = g.targetId >= 0 && mc.level != null ? mc.level.getEntity(g.targetId) : null;
    }

    private static int cutAt(double t) {
        for (int i = 0; i < SHOTS.length; i++) if (t < SHOTS[i].t1()) return i;
        return SHOTS.length - 1;
    }

    /** The shot at story time t, cut lens and all (into camX.., lookX.., camFov, camRoll). */
    /** The cut the last pose was in, and whether it glided in from the one before (rather than cutting). */
    private static int poseCut = -1;
    private static boolean poseGlide;

    private static void pose(double t) {
        int n = cutAt(t);
        Cut c = SHOTS[n];
        poseCut = n;
        poseGlide = false;
        camRoll = 0f;
        c.path().at(R, Mth.clamp((t - c.t0()) / (double) (c.t1() - c.t0()), 0.0D, 1.0D), t);
        camFov = (float) Mth.clamp(70.0D * c.lens(), 30.0D, 110.0D);
        // a cut that starts near where the last one ended glides on from it instead of cutting
        if (n > 0 && t - c.t0() < 12.0D) {
            double x = camX, y = camY, z = camZ, qx = lookX, qy = lookY, qz = lookZ;
            float fov = camFov, roll = camRoll;
            c.path().at(R, 0.0D, c.t0());
            double sx = camX, sy = camY, sz = camZ;
            Cut p = SHOTS[n - 1];
            camRoll = 0f;
            p.path().at(R, 1.0D, c.t0() - 0.001D);
            double d = Math.sqrt((camX - sx) * (camX - sx) + (camY - sy) * (camY - sy) + (camZ - sz) * (camZ - sz));
            if (d < 12.0D) {
                poseGlide = true;
                double e = ease((t - c.t0()) / 12.0D);
                float pf = (float) Mth.clamp(70.0D * p.lens(), 30.0D, 110.0D);
                put(lerp(e, camX, x), lerp(e, camY, y), lerp(e, camZ, z), lerp(e, lookX, qx), lerp(e, lookY, qy), lerp(e, lookZ, qz),
                        Mth.lerp((float) e, pf, fov), Mth.lerp((float) e, camRoll, roll));
            } else {
                put(x, y, z, qx, qy, qz, fov, roll);
            }
        }
    }

    private static void shot(G g, float t, Vec3 P, Vec3 T, float pt) {
        rig(g, P, T, pt);
        int first = SHOTS[0].t0();
        if (t < first) {
            // from the caster's own eyes, gliding into the first shot
            float u = Fx.smoother(t / first);
            pose(first);
            double ex = g.startEye.x, ey = g.startEye.y, ez = g.startEye.z;
            put(lerp(u, ex, camX), lerp(u, ey, camY), lerp(u, ez, camZ),
                    lerp(u, ex + g.startLook.x * 10.0D, lookX), lerp(u, ey + g.startLook.y * 10.0D, lookY),
                    lerp(u, ez + g.startLook.z * 10.0D, lookZ), Mth.lerp(u, g.startFov, camFov), camRoll * u);
            return;
        }
        if (g.light) {
            int homeAt = g.lightLen - 36;
            if (t < PEAK) { pose(t); return; }
            if (t < homeAt) {
                // after the climb: a slow orbit round the risen caster, looking up at them, the sky opening behind
                double u = (t - PEAK) / (double) (homeAt - PEAK), th = 2.6D + 1.1D * u, d = 12.0D - 3.0D * u;
                double dx = R.fx * Math.cos(th) + R.rx * Math.sin(th), dz = R.fz * Math.cos(th) + R.rz * Math.sin(th);
                look(R.cx + dx * d, R.cy - 3.0D + 2.5D * u, R.cz + dz * d, R.cx, R.cy + 0.6D, R.cz);
                camFov = 62f;
                camRoll = 0f;
                return;
            }
            // the return: back to the caster's own eyes
            double s2 = homeEase((t - homeAt) / 36.0D);
            double u = 1.0D, th = 2.6D + 1.1D * u, d = 12.0D - 3.0D * u;
            double dx = R.fx * Math.cos(th) + R.rx * Math.sin(th), dz = R.fz * Math.cos(th) + R.rz * Math.sin(th);
            look(R.cx + dx * d, R.cy - 3.0D + 2.5D * u, R.cz + dz * d, R.cx, R.cy + 0.6D, R.cz);
            Minecraft mc2 = Minecraft.getInstance();
            Vec3 eye2 = mc2.player.getEyePosition(pt), look2 = mc2.player.getViewVector(pt);
            put(lerp(s2, camX, eye2.x), lerp(s2, camY, eye2.y), lerp(s2, camZ, eye2.z),
                    lerp(s2, lookX, eye2.x + look2.x * 10.0D), lerp(s2, lookY, eye2.y + look2.y * 10.0D), lerp(s2, lookZ, eye2.z + look2.z * 10.0D),
                    Mth.lerp((float) s2, 62f, g.startFov), 0f);
            return;
        }
        if (t < HOME_FROM) { pose(t); return; }
        // the return: back to the caster's own eyes
        double s = homeEase((t - HOME_FROM) / (double) (DURATION - HOME_FROM));
        pose(HOME_FROM - 0.01D);
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.player.getEyePosition(pt), look = mc.player.getViewVector(pt);
        put(lerp(s, camX, eye.x), lerp(s, camY, eye.y), lerp(s, camZ, eye.z),
                lerp(s, lookX, eye.x + look.x * 10.0D), lerp(s, lookY, eye.y + look.y * 10.0D), lerp(s, lookZ, eye.z + look.z * 10.0D),
                Mth.lerp((float) s, camFov, g.startFov), camRoll * (float) (1.0D - s));
    }

    /** How far the camera is lifted to see over the land: last tick's and this tick's (eased), the lift wanted. */
    private static float sightPrev, sightCur, sightWant;
    /** The tick it was last worked out, and the cut it was worked out for. */
    private static int sightTick = Integer.MIN_VALUE, sightCut = -1;

    /**
     * Through every shot after the rise: if a hill, a wood or a wall stands between the camera and what it's looking
     * at (the opponent, the swords, the swirl, the strike), the camera rises over it, easing up and back down. It eases
     * per tick (the same at any frame rate) and on a hard cut starts at the new shot's own lift, so the last shot's
     * lift never drags into the next. If no height up to 48 blocks sees it (a roof over the opponent), it doesn't lift.
     */
    private static void keepSight(G g, Minecraft mc, float t, float pt) {
        boolean on = !g.holding && !g.light && t >= PEAK && t < HOME_FROM;
        if (!on) { sightPrev = sightCur = sightWant = 0f; sightCut = -1; return; }
        boolean cut = poseCut != sightCut && !poseGlide;
        sightCut = poseCut;
        boolean tick = sightTick != ClientState.tick;
        if (tick || cut) {
            sightTick = ClientState.tick;
            // what it looks at, out of the ground if it's in it
            BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
            double sy = lookY;
            for (int i = 0; i < 6 && !mc.level.getBlockState(bp.set(lookX, sy, lookZ)).getCollisionShape(mc.level, bp).isEmpty(); i++) sy += 1.0D;
            Vec3 subj = new Vec3(lookX, sy + 0.5D, lookZ);
            sightWant = 0f;
            for (int k = 0; k <= 12; k++) {
                float up = k * 4f;
                Vec3 cam = new Vec3(camX, camY + up, camZ);
                BlockHitResult hit = mc.level.clip(new ClipContext(subj, cam, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
                if (hit.getType() != HitResult.Type.BLOCK || hit.getLocation().distanceToSqr(cam) < 1.0D) { sightWant = up; break; }
            }
            if (cut) {
                sightPrev = sightCur = sightWant;
            } else if (tick) {
                sightPrev = sightCur;
                sightCur += (sightWant - sightCur) * (sightWant > sightCur ? 0.35f : 0.12f);
            }
        }
        camY += Mth.lerp(pt, sightPrev, sightCur);
    }

    /** Keeps the camera above the land (a little higher over a slope), and in a cave, on the caster's side of the walls. */
    private static void overLand(G g, Minecraft mc, float pt) {
        int bx = Mth.floor(camX), bz = Mth.floor(camZ);
        double floor = Double.NEGATIVE_INFINITY;
        // past the loaded chunks (Distant Horizons draws its far terrain there, low render distances especially)
        // the heightmap knows nothing: assume land up to a little above the higher of the two grounds we know
        double unknown = Math.max(g.oy, g.finaleSet ? g.ay : g.ty) + 6.0D;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int qx = bx + dx, qz = bz + dz;
                double h = mc.level.hasChunk(qx >> 4, qz >> 4) ? mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, qx, qz) : unknown;
                floor = Math.max(floor, h - 0.45D * Math.max(0.0D, Math.hypot(bx + dx + 0.5D - camX, bz + dz + 0.5D - camZ) - 0.7D));
            }
        }
        if (camY < floor + 1.2D) camY = floor + 1.2D;
        boolean roofed = mc.level.dimensionType().hasCeiling() || !mc.level.canSeeSky(BlockPos.containing(g.ox, g.oy + 2.0D, g.oz));
        if (!roofed) return;
        Vec3 eye = mc.player.getEyePosition(pt), cam = new Vec3(camX, camY, camZ), d = cam.subtract(eye);
        double len = d.length();
        if (len < 0.25D) return;
        BlockHitResult hit = mc.level.clip(new ClipContext(eye, cam, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != HitResult.Type.BLOCK) return;
        double keep = Math.max(0.05D, hit.getLocation().distanceTo(eye) - 0.45D) / len;
        camX = eye.x + d.x * keep; camY = eye.y + d.y * keep; camZ = eye.z + d.z * keep;
    }

    /** The beats of the film: a shove of the camera on each, a flash, a frame of ink. */
    private static void beats(G g, int age) {
        if (!g.local) return;
        if (age == 2) trauma(g, 0.2f);
        if (age == BANG) { trauma(g, 0.8f); g.flash = Math.max(g.flash, 0.45f); ink(g, false); }
        if (age >= 96 && age < 146 && age % 6 == 0) trauma(g, 0.05f);
        if (age == FIRE_START) trauma(g, 0.6f);
        if (age >= 188 && age < TUMBLE) trauma(g, 0.02f + 0.14f * (float) Math.pow((age - 188) / 15.0D, 1.6D));
        if (age == TUMBLE) { trauma(g, 0.9f); g.flash = Math.max(g.flash, 0.8f); }
        for (int i = 0; i < STABS.length; i++) if (age == STABS[i]) { trauma(g, 0.25f); ink(g, (i & 1) == 1); }
        if (age == ALL_AT_ONCE) trauma(g, 0.45f);
        if (age >= SWIRL_FROM && age < FORGE_FROM && (age - SWIRL_FROM) % 20 == 0) trauma(g, 0.06f + 0.1f * (age - SWIRL_FROM) / VORTEX);
        if (age == FORGE_FROM) { trauma(g, 0.4f); g.flash = Math.max(g.flash, 0.25f); }
        if (age >= DROP_FROM && age < FINALE_HIT && (age & 1) == 0) {
            float d = (age - DROP_FROM) / (float) (FINALE_HIT - DROP_FROM);
            trauma(g, 0.05f + 0.4f * d * d * d);
        }
        // the heavens split: four frames of ink, flickering between black-on-white and white-on-black
        if (age >= FINALE_HIT && age < FINALE_HIT + 4) ink(g, (age & 1) == 1);
    }

    private static void trauma(G g, float x) { g.shake = Math.max(g.shake, x * 2.0f); }

    private static void ink(G g, boolean invert) {
        g.ink = 1f;
        g.inkInvert = invert;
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
        if (g != null && mc.player != null && !g.holding && !g.light) face(mc.player, g, pt);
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
