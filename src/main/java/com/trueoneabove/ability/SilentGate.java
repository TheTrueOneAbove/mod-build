package com.trueoneabove.ability;

import com.trueoneabove.Sfx;
import com.trueoneabove.Crater;
import com.trueoneabove.Packets;
import com.trueoneabove.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Silent Gate (ported from God Wand): tap Alt. Magic circles write themselves across the sky over a field hundreds of
 * blocks wide and a vast gate comes down out of the clouds ahead of you and opens. Tap Alt again (or wait) and every
 * circle fires: beams of light lance down into every hostile creature for 160 blocks, pitting the ground they stand on.
 */
public final class SilentGate extends Power {
    public static final int FX_START = 0, FX_COMMAND = 1, FX_SHOTS = 2, FX_END = 3, FX_CANCEL = 4;
    public static final int BUILD = 480, WAIT = 480, BARRAGE = 400, ENDING = 238, BEAM_TICKS = 16;
    public static final int CIRCLE_START = 70, CIRCLE_FULL = 142, SLIT_START = 142, DESCENT_START = 158, DESCENT_END = 220,
            SHOCK = 236, OPEN_START = 340, OPEN_END = 412, BLOOM_START = 420, BLOOM_END = 470;
    public static final int CIRCLES = Platform.ANDROID ? 110 : 220;
    public static final double AHEAD = 256.0D, BASE = 170.0D, GATE_W = 144.0D, GATE_H = 256.0D, DROP = 368.0D;
    public static final double FIELD_SIDE = 250.0D, FIELD_BACK = 210.0D, FIELD_AHEAD = 370.0D, TARGET_RADIUS = 160.0D;
    private static final float DAMAGE = 80.0F, HEAVY = 6.0F;
    private static final int HEAVY_TICK = 120;
    /** The flag on a shot's circle number for the heavy beam. */
    public static final int HEAVY_FLAG = 4096;

    // ------------------------------------------------------------------ the layout (shared with the client)

    public static double hash(long v) {
        v ^= v >>> 33;
        v *= 0xff51afd7ed558ccdL;
        v ^= v >>> 33;
        v *= 0xc4ceb9fe1a85ec53L;
        v ^= v >>> 33;
        return (v >>> 40) / (double) (1L << 24);
    }

    private static double smooth(double x) {
        x = Math.max(0.0D, Math.min(1.0D, x));
        return x * x * (3.0D - 2.0D * x);
    }

    /** Forward along the caster's facing (yaw in degrees, Minecraft's convention). */
    public static double[] forward(float yaw) {
        double r = Math.toRadians(yaw);
        return new double[]{-Math.sin(r), Math.cos(r)};
    }

    /** Circle i of n: spread over the field round the caster, in five tiers 105..225 blocks up. */
    public static Vec3 circle(Vec3 anchor, float yaw, long seed, int i, int n) {
        double[] f = forward(yaw);
        double u = Math.sqrt((i + 0.5D) / n), th = i * 2.39996323D;
        double side = FIELD_SIDE * u * Math.cos(th);
        double half = (FIELD_AHEAD + FIELD_BACK) * 0.5D, mid = (FIELD_AHEAD - FIELD_BACK) * 0.5D;
        double ahead = mid + half * u * Math.sin(th);
        int tier = (int) (hash(seed + i * 31L) * 5.0D);
        double h = 105.0D + 30.0D * tier + hash(seed + i * 31L + 7L) * 8.0D - 4.0D;
        // right of forward is (-f.z, f.x)... (f.z, -f.x) is left; either is fine for a symmetric field
        return new Vec3(anchor.x + f[0] * ahead - f[1] * side, anchor.y + h, anchor.z + f[1] * ahead + f[0] * side);
    }

    public static double circleRadius(long seed, int i) { return 5.0D + 5.0D * hash(seed + i * 131L); }

    /** When circle i writes itself (age), nearest the caster first. */
    public static double circleBorn(long seed, int i, int n) {
        double u = Math.sqrt((i + 0.5D) / n);
        return CIRCLE_START + (CIRCLE_FULL - CIRCLE_START - 18) * u;
    }

    /** Each circle fires every 26..37 ticks of the barrage, starting at its own moment. */
    public static boolean fires(long seed, int i, int b) {
        if (b < 12 || b >= BARRAGE) return false;
        int period = 26 + (int) (hash(seed ^ (i * 977L)) * 12.0D);
        int off = (int) (hash(seed + i * 613L) * period);
        return (b + off) % period == 0;
    }

    /** The gate's middle (it faces the caster). */
    public static Vec3 gateCenter(Vec3 anchor, float yaw, double descent) {
        double[] f = forward(yaw);
        return new Vec3(anchor.x + f[0] * AHEAD, anchor.y + BASE + GATE_H * 0.5D + DROP * descent, anchor.z + f[1] * AHEAD);
    }

    /** 1 while the gate hangs high, easing down to 0 (set on its base) from 158 to 220, a small bounce after. */
    public static double gateDescent(double a) {
        if (a <= DESCENT_START) return 1.0D;
        if (a < DESCENT_END) return 1.0D - smooth((a - DESCENT_START) / (DESCENT_END - DESCENT_START));
        if (a < 230.0D) return -0.06D * Math.sin(Math.PI * (a - DESCENT_END) / 10.0D);
        return 0.0D;
    }

    /** How far open the doors are: stuck a moment, then swinging wide. */
    public static double gateOpen(double a) {
        if (a <= OPEN_START) return 0.0D;
        if (a < 365.0D) return 0.02D * smooth((a - OPEN_START) / 25.0D);
        if (a >= OPEN_END) return 1.0D;
        return 0.02D + 0.98D * smooth((a - 365.0D) / (OPEN_END - 365.0D));
    }

    // ------------------------------------------------------------------ casts

    private enum Phase { BUILD, WAIT, BARRAGE, END }

    private static final class Task {
        final ServerLevel level;
        final UUID owner;
        final int entity;
        final Vec3 anchor;
        final float yaw;
        final long seed;
        Phase phase = Phase.BUILD;
        long phaseAt;
        final int[] busy = new int[CIRCLES];
        List<LivingEntity> candidates = new ArrayList<>();
        boolean heavyDone;
        int craters;

        Task(ServerLevel level, UUID owner, int entity, Vec3 anchor, float yaw, long seed, long now) {
            this.level = level; this.owner = owner; this.entity = entity; this.anchor = anchor; this.yaw = yaw; this.seed = seed;
            this.phaseAt = now;
        }
    }

    private final Map<UUID, Task> tasks = new HashMap<>();

    @Override
    public void press(ServerPlayer p) {
        Task t = tasks.get(p.getUUID());
        if (t != null) {
            if (t.phase == Phase.WAIT) command(t);
            return;
        }
        if (p.isPassenger() || !Abilities.ready(p, Ability.SILENT_GATE)) return;
        ServerLevel lvl = p.serverLevel();
        long seed = lvl.getGameTime() * 31L + p.getUUID().getLeastSignificantBits();
        t = new Task(lvl, p.getUUID(), p.getId(), p.position(), p.getYRot(), seed, lvl.getGameTime());
        tasks.put(p.getUUID(), t);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.POWER_UP.get(), SoundSource.PLAYERS, 1.0F, Sfx.p(0.5F));
        lvl.playSound(null, t.anchor.x, t.anchor.y, t.anchor.z, Sfx.GW_GATE_BUILD.get(), SoundSource.PLAYERS, 30.0F, 1.0F);
        Abilities.fx(lvl, t.anchor, 640.0D, new Packets.AbilityFx(Ability.SILENT_GATE.ordinal(), FX_START, p.getId(),
                t.anchor.x, t.anchor.y, t.anchor.z, new float[]{t.yaw}, null, new long[]{seed}));
    }

    private void command(Task t) {
        t.phase = Phase.BARRAGE;
        t.phaseAt = t.level.getGameTime();
        Vec3 g = gateCenter(t.anchor, t.yaw, 0.0D);
        Sfx.stop(t.level, t.anchor, 640.0D, Sfx.GW_GATE_BUILD);
        t.level.playSound(null, t.anchor.x, t.anchor.y, t.anchor.z, Sfx.GW_GATE_COMMAND.get(), SoundSource.PLAYERS, 30.0F, 1.0F);
        t.level.playSound(null, t.anchor.x, t.anchor.y, t.anchor.z, Sfx.AWAKEN.get(), SoundSource.PLAYERS, 1.5F, Sfx.p(0.7F));
        t.level.playSound(null, g.x, g.y, g.z, Sfx.PULSE.get(), SoundSource.PLAYERS, 16.0F, Sfx.p(0.5F));
        Abilities.fx(t.level, t.anchor, 640.0D, new Packets.AbilityFx(Ability.SILENT_GATE, FX_COMMAND, t.entity, t.anchor));
    }

    @Override
    public boolean protects(Player p, DamageSource src) {
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        Task t = tasks.get(p.getUUID());
        return t != null && t.level == p.level();
    }

    @Override
    public void tick(MinecraftServer server) {
        if (tasks.isEmpty()) return;
        Iterator<Map.Entry<UUID, Task>> it = tasks.entrySet().iterator();
        while (it.hasNext()) {
            Task t = it.next().getValue();
            ServerPlayer caster = server.getPlayerList().getPlayer(t.owner);
            boolean here = caster != null && caster.isAlive() && caster.level() == t.level && !caster.isSpectator();
            long a = t.level.getGameTime() - t.phaseAt;
            if (!here && (t.phase == Phase.BUILD || t.phase == Phase.WAIT)) {
                Sfx.stop(t.level, t.anchor, 640.0D, Sfx.GW_GATE_BUILD);
                Abilities.fx(t.level, t.anchor, 640.0D, new Packets.AbilityFx(Ability.SILENT_GATE, FX_CANCEL, t.entity, t.anchor));
                it.remove();
                continue;
            }
            switch (t.phase) {
                case BUILD -> {
                    root(caster, t.anchor);
                    buildSounds(t, a);
                    if (a >= BUILD) {
                        t.phase = Phase.WAIT;
                        t.phaseAt = t.level.getGameTime();
                        caster.displayClientMessage(Component.literal("§fSilent Gate open: §7tap Alt to fire"), true);
                    }
                }
                case WAIT -> {
                    root(caster, t.anchor);
                    if (a >= WAIT) command(t);
                }
                case BARRAGE -> {
                    barrage(t, (int) a, here ? caster : null);
                    if (a >= BARRAGE + 12) {
                        t.phase = Phase.END;
                        t.phaseAt = t.level.getGameTime();
                        if (caster != null) Abilities.cooldown(caster, Ability.SILENT_GATE, 1200);
                        t.level.playSound(null, t.anchor.x, t.anchor.y, t.anchor.z, Sfx.GW_GATE_END.get(), SoundSource.PLAYERS, 30.0F, 1.0F);
                        Abilities.fx(t.level, t.anchor, 640.0D, new Packets.AbilityFx(Ability.SILENT_GATE, FX_END, t.entity, t.anchor));
                    }
                }
                case END -> {
                    if (a == 110) {
                        Vec3 g = gateCenter(t.anchor, t.yaw, 0.0D);
                        t.level.playSound(null, g.x, g.y, g.z, Sfx.POWER_DOWN.get(), SoundSource.PLAYERS, 16.0F, Sfx.p(0.5F));
                    }
                    if (a >= ENDING) it.remove();
                }
            }
        }
    }

    private static void root(ServerPlayer p, Vec3 at) {
        if (p.isFallFlying()) p.stopFallFlying();
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0.0F;
        if (p.position().distanceToSqr(at) > 1.0E-4D) p.connection.teleport(at.x, at.y, at.z, p.getYRot(), p.getXRot());
    }

    private static void buildSounds(Task t, long a) {
        ServerLevel lvl = t.level;
        Vec3 c = t.anchor;
        Vec3 g = gateCenter(t.anchor, t.yaw, gateDescent(a));
        if (a == 1) lvl.playSound(null, c.x, c.y, c.z, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 2.0F, 0.5F);
        if (a >= CIRCLE_START && a < CIRCLE_FULL && a % 6 == 0) {
            lvl.playSound(null, c.x, c.y + 40.0D, c.z, Sfx.CHIME.get(), SoundSource.PLAYERS, 6.0F, Sfx.p(0.5F + (a - CIRCLE_START) / 100.0F));
        }
        if (a == SLIT_START) lvl.playSound(null, c.x, c.y, c.z, Sfx.AWAKEN.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.5F));
        if (a == DESCENT_START) lvl.playSound(null, c.x, c.y, c.z, Sfx.RIFT.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.5F));
        if (a == DESCENT_END) {
            lvl.playSound(null, g.x, g.y, g.z, Sfx.SLAM.get(), SoundSource.PLAYERS, 16.0F, Sfx.p(0.4F));
            lvl.playSound(null, c.x, c.y, c.z, Sfx.BOOM.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.4F));
        }
        if (a == SHOCK) lvl.playSound(null, c.x, c.y, c.z, Sfx.CRACK.get(), SoundSource.PLAYERS, 2.5F, Sfx.p(0.6F));
        if (a == OPEN_START || a == 365) lvl.playSound(null, c.x, c.y, c.z, SoundEvents.IRON_DOOR_OPEN, SoundSource.PLAYERS, 3.0F, 0.3F);
        if (a == BLOOM_START) lvl.playSound(null, c.x, c.y, c.z, Sfx.PULSE.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.5F));
    }

    private static boolean eligible(LivingEntity e, ServerPlayer caster) {
        return e instanceof Enemy && Spell.target(e, caster);
    }

    private void barrage(Task t, int b, ServerPlayer caster) {
        ServerLevel lvl = t.level;
        if (b % 10 == 0 && caster != null) {
            AABB box = new AABB(t.anchor, t.anchor).inflate(TARGET_RADIUS);
            t.candidates = new ArrayList<>(lvl.getEntitiesOfClass(LivingEntity.class, box, e -> eligible(e, caster)
                    && e.position().distanceToSqr(t.anchor) <= TARGET_RADIUS * TARGET_RADIUS));
            t.candidates.sort(Comparator.comparingDouble(e -> e.position().distanceToSqr(t.anchor)));
        }
        t.candidates.removeIf(e -> !e.isAlive() || e.isRemoved());
        if (b % 10 == 0) t.craters = 0;
        List<Integer> shotIds = new ArrayList<>();
        List<Float> shotPos = new ArrayList<>();
        RandomSource rnd = RandomSource.create(t.seed + b);
        // the heaviest creature in reach is singled out for one great beam
        if (!t.heavyDone && b >= HEAVY_TICK && caster != null && !t.candidates.isEmpty()) {
            t.heavyDone = true;
            LivingEntity big = t.candidates.stream().filter(e -> lvl.canSeeSky(e.blockPosition()))
                    .max(Comparator.comparingDouble(LivingEntity::getMaxHealth)).orElse(t.candidates.get(0));
            int ci = nearest(t, big.getBoundingBox().getCenter());
            t.busy[ci] = b + BEAM_TICKS;
            Vec3 at = big.getBoundingBox().getCenter();
            Spell.hurt(big, caster, DAMAGE * HEAVY);
            shotIds.add(ci | HEAVY_FLAG);
            shotPos.add((float) at.x); shotPos.add((float) at.y); shotPos.add((float) at.z);
            Crater.pit(lvl, Mth.floor(at.x), Mth.floor(at.z), 5, rnd);
            lvl.playSound(null, at.x, at.y, at.z, Sfx.GW_GATE_KILL.get(), SoundSource.PLAYERS, 16.0F, 1.0F);
            lvl.playSound(null, at.x, at.y, at.z, Sfx.ZAP.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.6F));
        }
        int next = 0;
        for (int i = 0; i < CIRCLES; i++) {
            if (t.busy[i] > b || !fires(t.seed, i, b)) continue;
            t.busy[i] = b + BEAM_TICKS;
            Vec3 at;
            LivingEntity target = null;
            if (caster != null && !t.candidates.isEmpty()) {
                target = t.candidates.get(next++ % t.candidates.size());
                at = target.getBoundingBox().getCenter();
            } else {
                // nothing left to hit: the beam strikes the field
                Vec3 c = circle(t.anchor, t.yaw, t.seed, i, CIRCLES);
                double x = c.x + (rnd.nextDouble() - 0.5D) * 20.0D, z = c.z + (rnd.nextDouble() - 0.5D) * 20.0D;
                int ix = Mth.floor(x), iz = Mth.floor(z);
                if (!lvl.hasChunk(ix >> 4, iz >> 4)) continue;
                at = new Vec3(x, lvl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ix, iz), z);
            }
            shotIds.add(i);
            shotPos.add((float) at.x); shotPos.add((float) at.y); shotPos.add((float) at.z);
            if (target != null && caster != null) {
                Spell.hurt(target, caster, DAMAGE);
                int gx = Mth.floor(target.getX()), gz = Mth.floor(target.getZ());
                if (lvl.hasChunk(gx >> 4, gz >> 4) && target.getY() - lvl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, gz) < 8.0D
                        && t.craters++ < 6) Crater.pit(lvl, gx, gz, 3, rnd);
            } else if (t.craters++ < 3) {
                Crater.pit(lvl, Mth.floor(at.x), Mth.floor(at.z), 3, rnd);
            }
        }
        if (b % 160 == 0 && b < BARRAGE) {
            lvl.playSound(null, t.anchor.x, t.anchor.y, t.anchor.z, Sfx.GW_GATE_RAIN.get(), SoundSource.PLAYERS, 30.0F, 1.0F);
        }
        if (b % 8 == 0 && b < BARRAGE) {
            lvl.playSound(null, t.anchor.x, t.anchor.y + 60.0D, t.anchor.z, Sfx.PULSE.get(), SoundSource.PLAYERS, 8.0F, Sfx.p(1.6F));
        }
        if (shotIds.isEmpty()) return;
        int[] n = new int[shotIds.size()];
        float[] f = new float[shotPos.size()];
        for (int i = 0; i < n.length; i++) n[i] = shotIds.get(i);
        for (int i = 0; i < f.length; i++) f[i] = shotPos.get(i);
        Abilities.fx(lvl, t.anchor, 640.0D, new Packets.AbilityFx(Ability.SILENT_GATE.ordinal(), FX_SHOTS, t.entity,
                t.anchor.x, t.anchor.y, t.anchor.z, f, n, null));
        if (b % 4 == 0) {
            Vec3 p = new Vec3(f[0], f[1], f[2]);
            lvl.playSound(null, p.x, p.y, p.z, Sfx.GW_GATE_STRIKE.get(), SoundSource.PLAYERS, 6.0F, 1.0F);
        }
        if (rnd.nextInt(3) == 0) {
            Vec3 p = new Vec3(f[0], f[1], f[2]);
            lvl.playSound(null, p.x, p.y, p.z, Sfx.ZAP.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(1.2F + rnd.nextFloat() * 0.4F));
        }
    }

    private static int nearest(Task t, Vec3 to) {
        int best = 0;
        double bd = Double.MAX_VALUE;
        for (int i = 0; i < CIRCLES; i++) {
            double d = circle(t.anchor, t.yaw, t.seed, i, CIRCLES).distanceToSqr(to);
            if (d < bd) { bd = d; best = i; }
        }
        return best;
    }

    @Override
    public void forget(UUID id) {
        Task t = tasks.get(id);
        if (t != null && (t.phase == Phase.BUILD || t.phase == Phase.WAIT)) {
            Sfx.stop(t.level, t.anchor, 640.0D, Sfx.GW_GATE_BUILD);
            Abilities.fx(t.level, t.anchor, 640.0D, new Packets.AbilityFx(Ability.SILENT_GATE, FX_CANCEL, t.entity, t.anchor));
            tasks.remove(id);
        }
    }

    @Override
    public void reset() { tasks.clear(); }
}
