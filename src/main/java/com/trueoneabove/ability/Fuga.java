package com.trueoneabove.ability;

import com.trueoneabove.Sfx;
import com.trueoneabove.Packets;
import com.trueoneabove.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Fuga (ported from God Wand): hold Alt for ten seconds, rooted and untouchable, while a flame arrow forms in your
 * hand; let go and it flies (up to 160 blocks). Where it strikes a fireball swells, then a column of fire bursts up
 * out of it, burning out everything inside, and a ring of fire rolls out across the land.
 */
public final class Fuga extends Power {
    public static final int FX_CHARGE = 0, FX_READY = 1, FX_CANCEL = 2, FX_LAUNCH = 3, FX_IMPACT = 4, FX_END = 5;
    public static final int CHARGE = 200, ORB = 80, RETRACT = 225, END = 305, TRANSITION = 14;
    public static final double RANGE = 160.0D;
    public static final float COLUMN_HEIGHT = 384.0F;
    public static final float RADIUS = Platform.ANDROID ? 32.0F : 48.0F;
    private static final float DAMAGE = 9999.0F, OUTFLOW_DAMAGE = 800.0F;

    // ------------------------------------------------------------------ God Wand's FugaSequence

    /** How far the arrow has gone after t ticks: it starts slow and settles at four blocks a tick. */
    public static double flightDistance(double t) {
        return t <= 0.0D ? 0.0D : 4.0D * t - 18.0D * (1.0D - Math.exp(-t / 6.0D));
    }

    public static Vec3 arrowPosition(Vec3 from, Vec3 to, double t) {
        double d = from.distanceTo(to);
        if (d < 1.0E-9D) return from;
        return from.lerp(to, Math.max(0.0D, Math.min(1.0D, flightDistance(t) / d)));
    }

    /** The column's radius at impact age a: full from 80 to 225, then narrowing away to nothing at 305. */
    public static float columnRadius(double a) {
        if (a < ORB || a > END) return 0.0F;
        return (float) (RADIUS * (a <= RETRACT ? 1.0D : (END - a) / 80.0D));
    }

    /** The impact's clock as the fire sees it: slow while the orb swells, quick as the column bursts, slow again. */
    public static double visualAge(double a) {
        if (a < 80.0D) return a * 0.5D;
        if (a < 105.0D) return 40.0D + (a - 80.0D) * 0.8D;
        return 60.0D + (a - 105.0D) * 0.5D;
    }

    /** The ring of fire rolling out (0 while there's none). */
    public static float outflowRadius(double a) {
        double v = visualAge(a);
        if (v < 40.0D || v >= 150.0D) return 0.0F;
        return (float) (RADIUS * (0.6D + 1.0D * (v - 40.0D) / 110.0D));
    }

    // ------------------------------------------------------------------ casts

    private static final class Task {
        final ServerLevel level;
        final UUID owner;
        final int entity;
        final Vec3 anchor;
        int phase;
        long phaseAt;
        Vec3 origin, target, pos;
        boolean cratered;
        final Set<UUID> struck = new HashSet<>();
        final Map<UUID, Long> burnt = new HashMap<>();

        Task(ServerLevel level, UUID owner, int entity, Vec3 anchor, long now) {
            this.level = level; this.owner = owner; this.entity = entity; this.anchor = anchor; this.phaseAt = now;
        }
    }

    private final Map<UUID, Task> tasks = new HashMap<>();

    @Override
    public void press(ServerPlayer p) {
        if (tasks.containsKey(p.getUUID()) || p.isPassenger()) return;
        if (!Abilities.ready(p, Ability.FUGA)) return;
        ServerLevel lvl = p.serverLevel();
        Task t = new Task(lvl, p.getUUID(), p.getId(), p.position(), lvl.getGameTime());
        tasks.put(p.getUUID(), t);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.IGNITE.get(), SoundSource.PLAYERS, 0.6F, Sfx.p(0.5F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.GW_FUGA_CHARGE.get(), SoundSource.PLAYERS, 6.0F, 1.0F);
        Abilities.fx(lvl, p.position(), 160.0D, new Packets.AbilityFx(Ability.FUGA, FX_CHARGE, p.getId(), p.position()));
    }

    @Override
    public void hold(ServerPlayer p, int held) {
        Task t = tasks.get(p.getUUID());
        if (t == null || t.phase != 0) return;
        ServerLevel lvl = t.level;
        if (held < CHARGE && held % 12 == 0) {
            lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.FLAME.get(), SoundSource.PLAYERS, 0.8F + held / 300.0F, Sfx.p(0.6F + held / 400.0F));
        }
        if (held % 3 == 0) {
            Vec3 hand = p.getEyePosition().add(p.getLookAngle().scale(1.2D));
            lvl.sendParticles(ParticleTypes.FLAME, hand.x, hand.y, hand.z, 2, 0.25D, 0.25D, 0.25D, 0.01D);
        }
        if (held == CHARGE) {
            lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.FIREBALL.get(), SoundSource.PLAYERS, 1.2F, Sfx.p(0.5F));
            p.displayClientMessage(Component.literal("§6Fuga ready: let go"), true);
            Abilities.fx(lvl, p.position(), 160.0D, new Packets.AbilityFx(Ability.FUGA, FX_READY, p.getId(), p.position()));
        }
    }

    @Override
    public void release(ServerPlayer p, int held) {
        Task t = tasks.get(p.getUUID());
        if (t == null || t.phase != 0) return;
        if (held < CHARGE || !p.isAlive()) {
            cancel(t);
            tasks.remove(p.getUUID());
            if (p.isAlive()) p.displayClientMessage(Component.literal("§7Fuga: hold Alt 10 seconds"), true);
            return;
        }
        ServerLevel lvl = t.level;
        Vec3 look = p.getLookAngle();
        t.origin = t.pos = p.getEyePosition();
        t.target = t.origin.add(look.scale(RANGE));
        t.phase = 1;
        t.phaseAt = lvl.getGameTime();
        Abilities.cooldown(p, Ability.FUGA, 1200);
        Vec3 kick = look.scale(-0.55D);
        p.setDeltaMovement(kick.x, Math.max(0.12D, kick.y * 0.3D), kick.z);
        p.hurtMarked = true;
        Sfx.stop(lvl, p.position(), 160.0D, Sfx.GW_FUGA_CHARGE);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.GW_FUGA_RELEASE.get(), SoundSource.PLAYERS, 10.0F, 1.0F);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.FIREBALL.get(), SoundSource.PLAYERS, 1.5F, Sfx.p(0.4F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.IGNITE.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.5F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.CRACK.get(), SoundSource.PLAYERS, 1.5F, Sfx.p(1.4F));
        for (ServerPlayer pl : lvl.players()) {
            if (pl.position().distanceToSqr(p.position()) < 64.0D * 64.0D) pl.displayClientMessage(Component.literal("§6§lFuga."), true);
        }
        Abilities.fx(lvl, t.origin, 320.0D, new Packets.AbilityFx(Ability.FUGA, FX_LAUNCH, p.getId(), t.origin,
                (float) t.target.x, (float) t.target.y, (float) t.target.z));
    }

    private void cancel(Task t) {
        Sfx.stop(t.level, t.anchor, 160.0D, Sfx.GW_FUGA_CHARGE);
        t.level.playSound(null, t.anchor.x, t.anchor.y, t.anchor.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.0F, 0.8F);
        Abilities.fx(t.level, t.anchor, 160.0D, new Packets.AbilityFx(Ability.FUGA, FX_CANCEL, t.entity, t.anchor));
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
            if (t.phase == 0) {
                if (!here) { cancel(t); it.remove(); continue; }
                root(caster, t.anchor);
                continue;
            }
            if (t.phase == 1) {
                advance(t, here ? caster : null);
                continue;
            }
            long a = t.level.getGameTime() - t.phaseAt;
            impactTick(t, a, here ? caster : null);
            if (a >= END) {
                Abilities.fx(t.level, t.pos, 320.0D, new Packets.AbilityFx(Ability.FUGA, FX_END, t.entity, t.pos));
                it.remove();
            }
        }
    }

    private static void root(ServerPlayer p, Vec3 at) {
        if (p.isFallFlying()) p.stopFallFlying();
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0.0F;
        if (p.position().distanceToSqr(at) > 1.0E-4D) p.connection.teleport(at.x, at.y, at.z, p.getYRot(), p.getXRot());
    }

    /** The arrow in flight: on along its line until it meets the ground, a wall or something living. */
    private void advance(Task t, ServerPlayer caster) {
        ServerLevel lvl = t.level;
        Vec3 next = arrowPosition(t.origin, t.target, lvl.getGameTime() - t.phaseAt);
        Vec3 hit = null;
        if (!lvl.hasChunkAt(BlockPos.containing(next))) {
            hit = t.pos;
        } else {
            Entity ignore = caster;
            if (caster != null) {
                BlockHitResult bh = lvl.clip(new ClipContext(t.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
                if (bh.getType() != HitResult.Type.MISS) hit = bh.getLocation();
            } else {
                // no caster to clip for (they left): step along the line looking for anything solid
                double len = t.pos.distanceTo(next);
                for (double s = 0.0D; s <= len && hit == null; s += 0.5D) {
                    Vec3 q = t.pos.lerp(next, len < 1.0E-6D ? 1.0D : s / len);
                    BlockPos bp = BlockPos.containing(q);
                    if (!lvl.getBlockState(bp).getCollisionShape(lvl, bp).isEmpty()) hit = q;
                }
            }
            Vec3 end = hit != null ? hit : next;
            double best = hit != null ? t.pos.distanceToSqr(hit) : Double.MAX_VALUE;
            for (Entity e : lvl.getEntities(ignore, new AABB(t.pos, end).inflate(1.0D), e -> e.isAlive() && e.isPickable())) {
                if (caster != null && e instanceof LivingEntity le && !Spell.target(le, caster)) continue;
                AABB box = e.getBoundingBox().inflate(0.5D);
                Optional<Vec3> c = box.contains(t.pos) ? Optional.of(t.pos) : box.clip(t.pos, end);
                if (c.isPresent() && t.pos.distanceToSqr(c.get()) < best) { best = t.pos.distanceToSqr(c.get()); hit = c.get(); }
            }
        }
        if (hit == null && next.distanceToSqr(t.target) > 1.0E-6D) {
            if ((lvl.getGameTime() - t.phaseAt) % 3 == 0) lvl.sendParticles(ParticleTypes.FLAME, next.x, next.y, next.z, 6, 0.3D, 0.3D, 0.3D, 0.02D);
            t.pos = next;
            return;
        }
        Vec3 at = hit != null ? hit : next;
        // the fire takes hold on the ground under where it struck
        int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
        double y = at.y;
        if (lvl.hasChunk(x >> 4, z >> 4)) y = Math.max(lvl.getMinBuildHeight(), lvl.getHeight(Heightmap.Types.WORLD_SURFACE, x, z));
        t.pos = new Vec3(at.x, y, at.z);
        t.phase = 2;
        t.phaseAt = lvl.getGameTime() + TRANSITION;
        lvl.playSound(null, at.x, at.y, at.z, Sfx.GW_FUGA_END.get(), SoundSource.PLAYERS, 20.0F, 1.0F);
        lvl.playSound(null, at.x, at.y, at.z, Sfx.BOOM.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.7F));
        lvl.playSound(null, at.x, at.y, at.z, Sfx.IGNITE.get(), SoundSource.PLAYERS, 5.0F, Sfx.p(0.5F));
        Abilities.fx(lvl, t.pos, 384.0D, new Packets.AbilityFx(Ability.FUGA.ordinal(), FX_IMPACT, t.entity, t.pos.x, t.pos.y, t.pos.z,
                new float[]{RADIUS, (float) at.x, (float) at.y, (float) at.z}, null, null));
    }

    private void impactTick(Task t, long a, ServerPlayer caster) {
        ServerLevel lvl = t.level;
        Vec3 c = t.pos;
        if (a == 0) {
            lvl.playSound(null, c.x, c.y, c.z, Sfx.FIREBALL.get(), SoundSource.PLAYERS, 5.0F, Sfx.p(0.4F));
            lvl.playSound(null, c.x, c.y, c.z, Sfx.SURGE.get(), SoundSource.PLAYERS, 5.0F, Sfx.p(0.5F));
        }
        if (a >= 0 && a < ORB && a % 20 == 10) lvl.playSound(null, c.x, c.y, c.z, Sfx.FLAME.get(), SoundSource.PLAYERS, 5.0F, Sfx.p(0.5F));
        if (a == ORB) {
            lvl.playSound(null, c.x, c.y, c.z, Sfx.BOOM_HUGE.get(), SoundSource.PLAYERS, 12.0F, Sfx.p(0.4F));
            lvl.playSound(null, c.x, c.y, c.z, Sfx.CRACK.get(), SoundSource.PLAYERS, 10.0F, Sfx.p(0.6F));
            lvl.playSound(null, c.x, c.y, c.z, Sfx.THUNDER.get(), SoundSource.PLAYERS, 10.0F, Sfx.p(0.5F));
            lvl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 2.0D, c.z, 6, RADIUS * 0.3D, 2.0D, RADIUS * 0.3D, 0.0D);
        }
        if (a > ORB && a < END && a % 20 == 0) {
            lvl.playSound(null, c.x, c.y, c.z, Sfx.FLAME.get(), SoundSource.PLAYERS, 8.0F, Sfx.p(0.4F));
            lvl.playSound(null, c.x, c.y, c.z, SoundEvents.LAVA_AMBIENT, SoundSource.PLAYERS, 8.0F, 0.5F);
        }
        if (a > ORB && a < RETRACT && a % 4 == 0) {
            lvl.sendParticles(ParticleTypes.LAVA, c.x, c.y + 1.0D, c.z, 6, RADIUS * 0.4D, 1.0D, RADIUS * 0.4D, 0.0D);
        }
        // the crater: a deep bowl, its edge rippled, its floor burnt
        if (a == 72 && !t.cratered) {
            t.cratered = true;
            int r = Math.round(RADIUS);
            Carve.pit(lvl, (int) Math.floor(c.x), (int) Math.floor(c.y) - 1, (int) Math.floor(c.z), r, 64, (dx, dz) -> craterDepth(r, dx, dz), Carve.SCORCHED);
        }
        if (caster == null) return;
        // anything near the orb is held in the heat (slowed)
        if (a >= 0 && a < ORB && a % 10 == 0) {
            double reach = Math.min(57.6D, RADIUS * 1.2D);
            AABB box = new AABB(c.x - reach, c.y - 16.0D, c.z - reach, c.x + reach, c.y + 48.0D, c.z + reach);
            for (LivingEntity e : lvl.getEntitiesOfClass(LivingEntity.class, box, e -> Spell.target(e, caster))) {
                if (Math.hypot(e.getX() - c.x, e.getZ() - c.z) <= reach) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 3, false, false));
            }
        }
        if (a < ORB) return;
        // the column burns out everything standing in it
        float r = columnRadius(a);
        if (r > 0.0F) {
            AABB box = new AABB(c.x - r, lvl.getMinBuildHeight(), c.z - r, c.x + r, c.y + COLUMN_HEIGHT, c.z + r);
            for (LivingEntity e : lvl.getEntitiesOfClass(LivingEntity.class, box, e -> Spell.target(e, caster))) {
                if (Math.hypot(e.getX() - c.x, e.getZ() - c.z) > r || t.struck.contains(e.getUUID())) continue;
                if (Spell.hurt(e, caster, DAMAGE)) t.struck.add(e.getUUID());
            }
        }
        // the ring of fire rolling out past it
        float ring = outflowRadius(a);
        if (ring > 0.0F && a % 10 == 0) {
            double out = ring + 6.0D;
            AABB box = new AABB(c.x - out, c.y - 6.0D, c.z - out, c.x + out, c.y + 40.0D, c.z + out);
            for (LivingEntity e : lvl.getEntitiesOfClass(LivingEntity.class, box, e -> Spell.target(e, caster))) {
                double d = Math.hypot(e.getX() - c.x, e.getZ() - c.z);
                if (d < ring - 6.0D || d > out) continue;
                Spell.hurt(e, caster, OUTFLOW_DAMAGE);
                e.setRemainingFireTicks(Math.max(e.getRemainingFireTicks(), 100));
                Vec3 o = new Vec3(e.getX() - c.x, 0.0D, e.getZ() - c.z);
                o = o.lengthSqr() < 1.0E-4D ? new Vec3(1.0D, 0.0D, 0.0D) : o.normalize();
                e.setDeltaMovement(e.getDeltaMovement().add(o.x * 0.6D, 0.15D, o.z * 0.6D));
                e.hurtMarked = true;
            }
        }
    }

    /** God Wand's Fuga crater: a deep bowl whose edge wanders, depth 0.6 of its radius in the middle. */
    public static int craterDepth(int r, int dx, int dz) {
        double th = Math.atan2(dz, dx);
        double edge = r * (0.9D + 0.05D * Math.sin(th * 5.0D + 1.3D) + 0.035D * Math.sin(th * 11.0D + 0.4D) + 0.015D * Math.sin(th * 23.0D));
        double h = Math.sqrt(dx * dx + dz * dz) / edge;
        if (h > 1.0D) return 0;
        double noise = (((dx * 73856093) ^ (dz * 19349663)) & 255) / 255.0D;
        return 1 + (int) (r * 0.6D * Math.sqrt(1.0D - h * h) * (0.86D + 0.14D * noise));
    }

    @Override
    public void forget(UUID id) {
        Task t = tasks.get(id);
        if (t != null && t.phase == 0) {
            cancel(t);
            tasks.remove(id);
        }
    }

    @Override
    public void reset() { tasks.clear(); }
}
