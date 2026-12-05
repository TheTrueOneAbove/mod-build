package com.trueoneabove.ability;

import com.trueoneabove.Sfx;
import com.trueoneabove.Packets;
import com.trueoneabove.Platform;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * I am Atomic (ported from God Wand): hold Alt for nineteen seconds, rooted where you stand and untouchable, while the
 * ground lights up round you and the power folds in; let go and a column of light a hundred blocks wide and a
 * thousand high erupts round you, burning out almost everything inside it, then pressure waves roll out across the land.
 */
public final class Atomic extends Power {
    public static final int FX_CHARGE = 0, FX_ARM = 1, FX_CANCEL = 2, FX_RELEASE = 3, FX_BOOM = 4;
    public static final int CHARGE = 380, WORD = 396, WAIT = 406, DETONATION = 414, RETRACT = 574, END = 834;
    public static final int CAGE = 26, BEAM_DEPTH = 30;
    public static final float MAX_R = Platform.ANDROID ? 56.0F : 98.0F, BEAM_HEIGHT = 1024.0F;
    private static final int CRATER_DEPTH = Platform.ANDROID ? 12 : 16;
    private static final float DAMAGE = 9999.0F, SHOCK_DAMAGE = 15.0F;

    // ------------------------------------------------------------------ God Wand's AtomicSequence

    public static float phase(double t, double a, double b) {
        float x = (float) Math.max(0.0D, Math.min(1.0D, (t - a) / (b - a)));
        return x * x * (3.0F - 2.0F * x);
    }

    /** The sequence's clock: runs up to 406 and waits there until Alt comes up; then on from 406. */
    public static float castAge(double now, double started, double releasedAt) {
        if (releasedAt >= 0.0D && now >= releasedAt) return (float) (WAIT + now - releasedAt);
        return (float) Math.min(WAIT, Math.max(0.0D, now - started));
    }

    public static float shockRadius(double a) { return a < DETONATION ? 0.0F : MAX_R * phase(a, DETONATION, 534.0D); }

    public static float beamRadius(double a) { return shockRadius(a) * (1.0F - phase(a, RETRACT, 734.0D)); }

    public static float beamHeight(double a) { return a < DETONATION ? 0.0F : BEAM_HEIGHT * phase(a, DETONATION, 430.0D); }

    public static float pressure(double a) { return phase(a, 422.0D, 442.0D) * (1.0F - phase(a, 614.0D, 644.0D)); }

    /** The i-th (of four) pressure ring's radius: rolling out from the column's edge, 32 blocks a lap. */
    public static float pressureWave(double a, int i) {
        if (pressure(a) <= 0.0F) return 0.0F;
        double k = (a - DETONATION) / 30.0D + i * 0.25D;
        return beamRadius(a) + (float) (k - Math.floor(k)) * 32.0F;
    }

    private static boolean pressureCrosses(double a, int i, double d) {
        if (d <= MAX_R || d > MAX_R + 32.0D || pressure(a) <= 0.15F || pressure(a - 1.0D) <= 0.15F) return false;
        float r0 = pressureWave(a - 1.0D, i), r1 = pressureWave(a, i);
        return r1 >= r0 && d >= r0 - 1.25D && d <= r1 + 1.25D;
    }

    private static float damage(double d) { return (float) Math.max(0.0D, DAMAGE * (1.0D - Math.min(d, MAX_R) / MAX_R)); }

    // ------------------------------------------------------------------ casts

    private static final class Task {
        final ServerLevel level;
        final UUID owner;
        final int entity;
        Vec3 center;
        long started, releasedAt = -1L;
        boolean armed, exploded, said;
        final Set<UUID> struck = new HashSet<>();
        final Map<UUID, Long> pressureHits = new HashMap<>();

        Task(ServerLevel level, UUID owner, int entity, Vec3 center, long started) {
            this.level = level; this.owner = owner; this.entity = entity; this.center = center; this.started = started;
        }

        float age() { return castAge(level.getGameTime(), started, releasedAt); }
    }

    private final Map<UUID, Task> tasks = new HashMap<>();
    /** Casters kept from fall damage for a few seconds after (they hung in the air the whole time). */
    private final Map<UUID, Long> safeLanding = new HashMap<>();

    @Override
    public void press(ServerPlayer p) {
        if (tasks.containsKey(p.getUUID()) || p.isPassenger()) return;
        if (!Abilities.ready(p, Ability.ATOMIC)) return;
        ServerLevel lvl = p.serverLevel();
        Task t = new Task(lvl, p.getUUID(), p.getId(), p.position(), lvl.getGameTime());
        tasks.put(p.getUUID(), t);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.POWER_UP.get(), SoundSource.PLAYERS, 0.8F, Sfx.p(0.6F));
        lvl.playSound(null, t.center.x, t.center.y, t.center.z, Sfx.GW_ATOMIC_CHARGE.get(), SoundSource.PLAYERS, 16.0F, 1.0F);
        Abilities.fx(lvl, t.center, 256.0D, new Packets.AbilityFx(Ability.ATOMIC, FX_CHARGE, p.getId(), t.center));
    }

    @Override
    public void hold(ServerPlayer p, int held) {
        Task t = tasks.get(p.getUUID());
        if (t == null || t.armed || held < CHARGE) return;
        // armed: the charge is complete, the power waits on Alt coming up
        t.armed = true;
        t.started = t.level.getGameTime() - CHARGE;
        Abilities.fx(t.level, t.center, 256.0D, new Packets.AbilityFx(Ability.ATOMIC, FX_ARM, p.getId(), t.center));
    }

    @Override
    public void release(ServerPlayer p, int held) {
        Task t = tasks.get(p.getUUID());
        if (t == null || t.releasedAt >= 0L) return;
        if (!t.armed) {
            cancel(t);
            tasks.remove(p.getUUID());
            if (p.isAlive()) p.displayClientMessage(Component.literal("§7I am Atomic: hold Alt 19 seconds"), true);
            return;
        }
        long now = t.level.getGameTime();
        t.releasedAt = Math.max(now, t.started + WAIT + 3L);
        Abilities.fx(t.level, t.center, 512.0D, new Packets.AbilityFx(Ability.ATOMIC, FX_RELEASE, p.getId(), t.center, t.releasedAt - now));
    }

    private void cancel(Task t) {
        Sfx.stop(t.level, t.center, 512.0D, Sfx.GW_ATOMIC_CHARGE);
        t.level.playSound(null, t.center.x, t.center.y, t.center.z, Sfx.POWER_DOWN.get(), SoundSource.PLAYERS, 2.0F, Sfx.p(0.6F));
        Abilities.fx(t.level, t.center, 256.0D, new Packets.AbilityFx(Ability.ATOMIC, FX_CANCEL, t.entity, t.center));
    }

    @Override
    public boolean protects(Player p, DamageSource src) {
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        Task t = tasks.get(p.getUUID());
        if (t != null && t.level == p.level() && t.age() < END) return true;
        Long safe = safeLanding.get(p.getUUID());
        return safe != null && src.is(DamageTypeTags.IS_FALL) && p.level().getGameTime() < safe;
    }

    @Override
    public void tick(MinecraftServer server) {
        if (!safeLanding.isEmpty()) {
            long now = server.overworld().getGameTime();
            safeLanding.values().removeIf(until -> until < now - 1200L);
        }
        if (tasks.isEmpty()) return;
        Iterator<Map.Entry<UUID, Task>> it = tasks.entrySet().iterator();
        while (it.hasNext()) {
            Task t = it.next().getValue();
            ServerPlayer caster = server.getPlayerList().getPlayer(t.owner);
            boolean here = caster != null && caster.isAlive() && caster.level() == t.level && !caster.isSpectator();
            if (!here && !t.exploded) {
                cancel(t);
                it.remove();
                continue;
            }
            float a = t.age();
            if (here && a < 826.0F) root(caster, t);
            sounds(t, a, caster);
            if (!t.exploded && a >= DETONATION) detonate(t, caster);
            if (t.exploded) strike(t, a, here ? caster : null);
            if (a >= END) {
                if (caster != null) {
                    safeLanding.put(t.owner, t.level.getGameTime() + 80L);
                    caster.fallDistance = 0.0F;
                }
                it.remove();
            }
        }
    }

    /** The caster hangs where they stood until it's over. */
    private static void root(ServerPlayer p, Task t) {
        if (p.isFallFlying()) p.stopFallFlying();
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0.0F;
        if (p.position().distanceToSqr(t.center) > 1.0E-4D) {
            p.connection.teleport(t.center.x, t.center.y, t.center.z, p.getYRot(), p.getXRot());
        }
    }

    private static void sounds(Task t, float a, ServerPlayer caster) {
        ServerLevel lvl = t.level;
        Vec3 c = t.center;
        int ia = (int) a;
        if (a < WAIT && ia % 28 == 0 && ia > 0) lvl.playSound(null, c.x, c.y, c.z, Sfx.HEARTBEAT.get(), SoundSource.PLAYERS, 2.0F + a / 200.0F, Sfx.p(0.6F));
        if (a < CHARGE && ia % 40 == 20) lvl.playSound(null, c.x, c.y, c.z, Sfx.HUM.get(), SoundSource.PLAYERS, 2.5F, Sfx.p(0.5F + a / 760.0F));
        if (a < CHARGE && ia % 6 == 0) {
            lvl.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y + 0.2D, c.z, 4, CAGE * 0.4D, 0.1D, CAGE * 0.4D, 0.02D);
            lvl.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 0.2D, c.z, 1, CAGE * 0.4D, 0.1D, CAGE * 0.4D, 0.02D);
        }
        // the premium layers: a riser that lands on the word, the katana leaving its sheath as the blade forms
        if (ia == 236) lvl.playSound(null, c.x, c.y, c.z, Sfx.ATOMIC_RISER.get(), SoundSource.PLAYERS, 3.0F, 1.0F);
        if (ia == 300) lvl.playSound(null, c.x, c.y, c.z, Sfx.ATOMIC_DRAW.get(), SoundSource.PLAYERS, 3.5F, 1.0F);
        if (ia == 170 || ia == 230 || ia == 290) lvl.playSound(null, c.x, c.y, c.z, Sfx.SURGE.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.5F));
        if (!t.said && a >= WORD) {
            t.said = true;
            lvl.playSound(null, c.x, c.y, c.z, Sfx.AWAKEN.get(), SoundSource.PLAYERS, 4.0F, Sfx.p(1.6F));
            for (ServerPlayer pl : lvl.players()) {
                if (pl.position().distanceToSqr(c) < 128.0D * 128.0D) pl.displayClientMessage(Component.literal("§fI am... §d§lAtomic."), true);
            }
        }
        if (ia == 400) lvl.playSound(null, c.x, c.y, c.z, Sfx.POWER_DOWN.get(), SoundSource.PLAYERS, 4.0F, Sfx.p(0.5F));
        if (t.exploded && a < RETRACT && ia % 40 == 0) {
            lvl.playSound(null, c.x, c.y, c.z, Sfx.PULSE.get(), SoundSource.PLAYERS, 8.0F, Sfx.p(0.5F));
        }
        if (t.exploded && ia % 30 == 10 && pressure(a) > 0.15F) {
            lvl.playSound(null, c.x, c.y, c.z, Sfx.BOOM.get(), SoundSource.PLAYERS, 6.0F, Sfx.p(0.4F));
        }
    }

    private void detonate(Task t, ServerPlayer caster) {
        t.exploded = true;
        ServerLevel lvl = t.level;
        Vec3 c = t.center;
        if (caster != null) Abilities.cooldown(caster, Ability.ATOMIC, 1200);
        lvl.playSound(null, c.x, c.y, c.z, Sfx.GW_ATOMIC_BLAST.get(), SoundSource.PLAYERS, 24.0F, 1.0F);
        lvl.playSound(null, c.x, c.y, c.z, Sfx.ATOMIC_FLURRY.get(), SoundSource.PLAYERS, 8.0F, 1.0F);
        lvl.playSound(null, c.x, c.y, c.z, Sfx.ATOMIC_BLAST.get(), SoundSource.PLAYERS, 12.0F, 1.0F);
        lvl.playSound(null, c.x, c.y, c.z, Sfx.SHIMMER.get(), SoundSource.PLAYERS, 6.0F, 0.9F);
        lvl.playSound(null, c.x, c.y, c.z, Sfx.BOOM_HUGE.get(), SoundSource.PLAYERS, 5.0F, Sfx.p(0.4F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.THUNDER.get(), SoundSource.PLAYERS, 12.0F, Sfx.p(0.5F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.CRACK.get(), SoundSource.PLAYERS, 10.0F, Sfx.p(0.5F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.RIFT.get(), SoundSource.PLAYERS, 10.0F, Sfx.p(0.5F));
        lvl.sendParticles(ParticleTypes.FLASH, c.x, c.y + 1.0D, c.z, 4, 2.0D, 2.0D, 2.0D, 0.0D);
        Abilities.fx(lvl, c, 512.0D, new Packets.AbilityFx(Ability.ATOMIC, FX_BOOM, t.entity, c));
        // the ground inside the column is burnt away, sixteen blocks under its own surface
        int r = (int) MAX_R;
        Carve.sink(lvl, (int) Math.floor(c.x), (int) Math.floor(c.y), (int) Math.floor(c.z), r,
                (dx, dz) -> dx * dx + dz * dz <= 9 ? CRATER_DEPTH + 4 : CRATER_DEPTH, GLASSED);
    }

    private static final Carve.Lining GLASSED = (r, rr) -> {
        float f = r.nextFloat();
        return (f < 0.4F ? Blocks.BLACKSTONE : f < 0.65F ? Blocks.BASALT : f < 0.8F ? Blocks.SMOOTH_BASALT
                : f < 0.92F ? Blocks.OBSIDIAN : Blocks.MAGMA_BLOCK).defaultBlockState();
    };

    /** The column burns out what stands in it; pressure waves knock down what's beyond. */
    private static void strike(Task t, float a, ServerPlayer caster) {
        if (caster == null) return;
        ServerLevel lvl = t.level;
        Vec3 c = t.center;
        float r = beamRadius(a);
        if (r > 0.0F && a < RETRACT) {
            AABB box = new AABB(c.x - r, c.y - 14.0D, c.z - r, c.x + r, c.y + BEAM_HEIGHT, c.z + r);
            for (LivingEntity e : lvl.getEntitiesOfClass(LivingEntity.class, box, e -> Spell.target(e, caster))) {
                double d = Math.hypot(e.getX() - c.x, e.getZ() - c.z);
                if (d > r || !t.struck.add(e.getUUID())) continue;
                if (Spell.hurt(e, caster, damage(d))) {
                    Vec3 out = new Vec3(e.getX() - c.x, 0.0D, e.getZ() - c.z);
                    out = out.lengthSqr() < 1.0E-4D ? new Vec3(1.0D, 0.0D, 0.0D) : out.normalize();
                    out = out.scale(1.8D * (1.0D - d / MAX_R));
                    e.push(out.x, Math.min(0.8D, out.length() * 0.4D), out.z);
                    e.hurtMarked = true;
                }
            }
        }
        if (pressure(a) > 0.15F) {
            double out = MAX_R + 32.0D;
            long now = lvl.getGameTime();
            AABB ring = new AABB(c.x - out, c.y - 2.0D, c.z - out, c.x + out, c.y + 3.0D, c.z + out);
            for (LivingEntity e : lvl.getEntitiesOfClass(LivingEntity.class, ring, e -> Spell.target(e, caster))) {
                if (now - t.pressureHits.getOrDefault(e.getUUID(), -100L) < 10L) continue;
                double d = Math.hypot(e.getX() - c.x, e.getZ() - c.z);
                for (int i = 0; i < 4; i++) {
                    if (!pressureCrosses(a, i, d)) continue;
                    t.pressureHits.put(e.getUUID(), now);
                    if (Spell.hurt(e, caster, SHOCK_DAMAGE)) {
                        Vec3 o = new Vec3(e.getX() - c.x, 0.0D, e.getZ() - c.z).normalize().scale(0.45D);
                        e.push(o.x, 0.12D, o.z);
                        e.hurtMarked = true;
                    }
                    break;
                }
            }
        }
    }

    @Override
    public void forget(UUID id) {
        Task t = tasks.get(id);
        if (t != null && !t.exploded) {
            cancel(t);
            tasks.remove(id);
        }
        safeLanding.remove(id);
    }

    @Override
    public void reset() {
        tasks.clear();
        safeLanding.clear();
    }
}
