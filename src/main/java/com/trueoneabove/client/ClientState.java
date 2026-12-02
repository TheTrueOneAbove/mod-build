package com.trueoneabove.client;

import net.minecraft.client.CameraType;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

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

    public static final List<Domain> DOMAINS = new ArrayList<>();
    /** How deeply the local camera is inside a domain (0..1), previous and current tick. */
    public static float domainK, prevDomainK;
    public static CameraType domainPrevCam;

    /** Ticks during which the caster is locked in the hand-sign animation. */
    public static final int DOMAIN_POSE_TICKS = 90;

    /** Flarial / Atlas empowerment bursts in progress. */
    public static final List<Empower> EMPOWERS = new ArrayList<>();
    /** Which item each authority holder used (0 Flarial, 1 Atlas, -1 unknown): drives the aura colour. */
    public static final Map<UUID, Integer> AURA_KIND = new HashMap<>();
    public static int auraCount;

    /** Dimension title card ("JayRSky", "Wonderland"...). */
    public static int arrivalStart = -1000;
    public static String arrivalName = "";
    public static int arrivalKind;
    public static boolean arrivalSovereign;

    /** Blocks a black hole tore out of the ground, flying in (purely visual; the server already removed them). */
    public static final List<Debris> DEBRIS = new ArrayList<>();

    public static final class Debris {
        public double x, y, z, px, py, pz, vx, vy, vz;
        public final double hx, hy, hz;
        public final float capture, spinX, spinZ;
        public final net.minecraft.world.level.block.state.BlockState state;
        public int age;

        public Debris(double x, double y, double z, double hx, double hy, double hz, float capture,
                      net.minecraft.world.level.block.state.BlockState state, float spinX, float spinZ) {
            this.x = px = x; this.y = py = y; this.z = pz = z;
            this.hx = hx; this.hy = hy; this.hz = hz; this.capture = capture; this.state = state;
            this.spinX = spinX; this.spinZ = spinZ;
            vy = 0.35D;
        }
    }

    /** How many flying blocks may exist at once: fewer on phones and low quality. */
    public static int debrisCap() {
        if (Device.phone()) return 60;
        return quality == 0 ? 40 : quality == 1 ? 100 : 180;
    }

    /** Universe cuts in progress. */
    public static final List<Cut> CUTS = new ArrayList<>();
    /** The local player's last cut, for the first-person follow-through swing: start tick and which way it went. */
    public static int cutSwingStart = -1000;
    public static float cutSwingSide = 1f;

    public static final class Cut {
        public final double ox, oy, oz;
        public final float fx, fy, fz, ax, ay, az, len, h;
        public final int kind, start;
        public final UUID owner;
        /** Cut with Flarial / Atlas Sunder: 10x stronger, drawn bigger. */
        public final boolean sunder;

        public Cut(com.trueoneabove.Packets.Cut m, int start) {
            ox = m.ox; oy = m.oy; oz = m.oz; fx = m.fx; fy = m.fy; fz = m.fz; ax = m.ax; ay = m.ay; az = m.az;
            len = m.len; h = m.h; kind = m.kind & 3; sunder = (m.kind & 4) != 0; this.start = start; owner = m.owner;
        }
    }

    /** Open white holes (The Will of JayRSky), by caster. */
    public static final Map<UUID, WhiteHole> WHITE_HOLES = new HashMap<>();
    /** Chunks being reshaped by the Will, by ChunkPos.asLong. */
    public static final Map<Long, WillChunk> WILL_CHUNKS = new HashMap<>();

    public static final class WhiteHole {
        public final double x, y, z;
        public final int start;
        public final boolean lesser;
        public int end = -1;

        public WhiteHole(double x, double y, double z, int start, boolean lesser) {
            this.x = x; this.y = y; this.z = z; this.start = start; this.lesser = lesser;
        }
    }

    public static final class WillChunk {
        public final int cx, cz, start;
        public int done = -1;

        public WillChunk(int cx, int cz, int start) { this.cx = cx; this.cz = cz; this.start = start; }
    }

    /** Entities being spaghettified into a rift, by entity id. */
    public static final Map<Integer, Spag> SPAG = new HashMap<>();

    public static final class Spag {
        public final double x, y, z;
        public final int start, ticks;

        public Spag(double x, double y, double z, int start, int ticks) {
            this.x = x; this.y = y; this.z = z; this.start = start; this.ticks = ticks;
        }
    }
    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> lastDim;

    public static final class Empower {
        public final UUID id;
        public final int start, kind;

        Empower(UUID id, int start, int kind) { this.id = id; this.start = start; this.kind = kind; }
    }

    public static void startEmpower(UUID id, int kind) {
        EMPOWERS.removeIf(e -> e.id.equals(id));
        EMPOWERS.add(new Empower(id, tick, kind));
        if (EMPOWERS.size() > 6) EMPOWERS.remove(0);
    }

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
        /** Lesser rift (Power of JayRSky): smaller, shorter-lived. */
        public final boolean lesser;
        /** Giant black hole left by a universe cut. */
        public final boolean giant;
        public final int life;
        public final float scale;
        /** For the giant hole: the slash's forward and blade axes, so its disc lies in the cut. Null otherwise. */
        public float[] cutAxes;

        Hole(double x, double y, double z, int start, UUID puncher, int size, float scale) {
            this.x = x; this.y = y; this.z = z; this.start = start; this.puncher = puncher;
            this.lesser = size == 1;
            this.giant = size == 2;
            this.life = lesser ? 60 : giant ? 120 : 100;
            this.scale = scale > 0f ? scale : lesser ? 0.62f : 1f;
        }
    }

    public static final class Domain {
        public final int start, duration;
        public final double x, y, z;
        public final UUID caster;
        public boolean init;
        public float bodyYaw;

        Domain(int start, int duration, double x, double y, double z, UUID caster) {
            this.start = start; this.duration = duration; this.x = x; this.y = y; this.z = z; this.caster = caster;
        }
    }

    public static void startDomain(UUID caster, double x, double y, double z, int duration) {
        DOMAINS.removeIf(d -> d.caster.equals(caster));
        DOMAINS.add(new Domain(tick, duration, x, y, z, caster));
        if (DOMAINS.size() > 2) DOMAINS.remove(0);
    }

    public static Domain domainOf(UUID caster) {
        for (Domain d : DOMAINS) if (d.caster.equals(caster)) return d;
        return null;
    }

    /** True while the local player must not move: the caster during the hand sign, anyone else inside a domain. */
    public static boolean domainLocks(Minecraft mc) {
        if (mc.player == null || DOMAINS.isEmpty()) return false;
        for (Domain d : DOMAINS) {
            int t = tick - d.start;
            if (t >= d.duration) continue;
            if (d.caster.equals(mc.player.getUUID())) {
                if (t < DOMAIN_POSE_TICKS) return true;
                continue;
            }
            if (TrueOneAboveMod.isTheOne(mc.player)) continue;
            if (mc.player.position().distanceTo(new Vec3(d.x, d.y, d.z)) < Fx.waveRadius(t) - 1f) return true;
        }
        return false;
    }

    public static void startAscension(UUID id, int duration) {
        ASCENSIONS.put(id, new Ascension(tick, duration));
    }

    public static Hole addHole(double x, double y, double z, UUID puncher, int size, float scale) {
        Hole h = new Hole(x, y, z, tick, puncher, size, scale);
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
        DOMAINS.clear();
        EMPOWERS.clear();
        SPAG.clear();
        WHITE_HOLES.clear();
        CUTS.clear();
        DEBRIS.clear();
        WILL_CHUNKS.clear();
        AURA_KIND.clear();
        auraCount = 0;
        com.trueoneabove.Powers.REMOTE.clear();
        arrivalStart = -1000;
        lastDim = null;
        domainK = prevDomainK = 0f;
        domainPrevCam = null;
        shake = prevShake = fovKick = prevFovKick = flashA = prevFlashA = 0f;
        impactStart = -1000;
        destSent = false;
        prevCamera = null;
        punchCooldown = 0;
    }
}
