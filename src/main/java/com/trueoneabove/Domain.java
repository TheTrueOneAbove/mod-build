package com.trueoneabove;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Server side of the Crouch + Right Shift domain expansion ("God's Rule").
 * Everyone caught inside is rendered helpless for 30 seconds. Once the barrier has finished expanding, it is
 * sealed: nobody else gets in (walking, flying, riding, teleporting or ender pearls), and anything thrown in
 * from outside vanishes at the wall. Uses only short-lived potion effects, so nothing
 * persists on an entity if the server stops mid-domain.
 */
public final class Domain {
    public static final int DURATION = 600;
    public static final int RADIUS = 40;

    private static final class Active {
        final ServerLevel level;
        final Vec3 center;
        final UUID caster;
        int age;
        /** Entities that were swept up by the barrier (or appeared inside it); everything else is kept out. */
        final Set<UUID> inside = new HashSet<>();

        Active(ServerLevel level, Vec3 center, UUID caster) {
            this.level = level; this.center = center; this.caster = caster;
        }
    }

    private static final Map<UUID, Active> ACTIVE = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    private Domain() {}

    private static void sound(ServerLevel level, Vec3 p, SoundEvent e, float vol, float pitch) {
        level.playSound(null, p.x, p.y, p.z, e, SoundSource.PLAYERS, vol, pitch);
    }

    public static boolean isActive(UUID caster) { return ACTIVE.containsKey(caster); }

    public static void start(ServerPlayer p) {
        if (!TrueOneAboveMod.isTheOne(p) || ACTIVE.containsKey(p.getUUID())) return;
        long now = p.serverLevel().getServer().getTickCount();
        Long last = COOLDOWN.get(p.getUUID());
        if (last != null && now >= last && now - last < 100) return;

        ServerLevel level = p.serverLevel();
        Vec3 c = p.position();
        ACTIVE.put(p.getUUID(), new Active(level, c, p.getUUID()));

        TrueOneAboveMod.PACKET_HANDLER.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        c.x, c.y, c.z, 256.0D, level.dimension())),
                new Packets.DomainStart(p.getUUID(), c.x, c.y, c.z, DURATION));
        sound(level, c, SoundEvents.BEACON_ACTIVATE, 3.0F, 0.6F);
    }

    public static void reset() {
        ACTIVE.clear();
        COOLDOWN.clear();
    }

    public static void forget(UUID id) {
        COOLDOWN.remove(id);
    }

    public static void tick() {
        if (ACTIVE.isEmpty()) return;
        Iterator<Active> it = ACTIVE.values().iterator();
        while (it.hasNext()) {
            Active a = it.next();
            a.age++;
            ServerPlayer caster = a.level.getServer().getPlayerList().getPlayer(a.caster);
            boolean over = a.age >= DURATION || caster == null || !caster.isAlive() || caster.serverLevel() != a.level;
            if (!over) apply(a, caster);
            if (over) {
                sound(a.level, a.center, SoundEvents.GLASS_BREAK, 4.0F, 0.5F);
                sound(a.level, a.center, SoundEvents.BEACON_DEACTIVATE, 3.0F, 0.7F);
                COOLDOWN.put(a.caster, (long) a.level.getServer().getTickCount());
                it.remove();
            }
        }
    }

    private static double waveRadius(int age) {
        float prog = Math.min(1f, age / 50f);
        return RADIUS * (1.0D - Math.pow(1.0D - prog, 3.0D));
    }

    /** Sweeps entities into the domain while it expands, then bounces back anything that tries to enter. */
    private static void barrier(Active a, ServerPlayer caster) {
        double wave = waveRadius(a.age);
        double wave2 = wave * wave;
        AABB box = new AABB(a.center, a.center).inflate(RADIUS + 8.0D);
        for (Entity e : a.level.getEntitiesOfClass(Entity.class, box,
                e -> e != caster && !e.isSpectator() && !(e instanceof Player cp && TrueOneAboveMod.isTheOne(cp))
                        && (e instanceof LivingEntity || e instanceof Projectile || e instanceof AbstractMinecart
                        || e instanceof Boat))) {
            double d2 = e.position().distanceToSqr(a.center);
            if (d2 > wave2) continue;
            // only what the barrier swept up while expanding is inside; once it's up, the door is shut
            if (a.age <= 50) {
                a.inside.add(e.getUUID());
                continue;
            }
            if (a.inside.contains(e.getUUID())) continue;
            // arrows and the like fired by someone inside belong inside
            if (e instanceof Projectile pr && pr.getOwner() != null
                    && (pr.getOwner() == caster || a.inside.contains(pr.getOwner().getUUID()))) {
                a.inside.add(e.getUUID());
                continue;
            }
            // An outsider crossed the boundary: put it back where it was a tick ago and shove it away.
            Vec3 out = e.position().subtract(a.center);
            if (out.lengthSqr() < 1.0E-6D) continue;
            out = out.normalize();
            double bx = e.xo, by = e.yo, bz = e.zo;
            if (new Vec3(bx, by, bz).distanceToSqr(a.center) <= wave2) {
                Vec3 p = a.center.add(out.scale(RADIUS + 1.5D));
                bx = p.x; by = p.y; bz = p.z;
            }
            if (e instanceof Projectile) {
                // thrown in from outside (ender pearls too): it simply never arrives
                e.discard();
                continue;
            }
            e.stopRiding();
            if (e instanceof ServerPlayer sp) {
                sp.connection.teleport(bx, by, bz, sp.getYRot(), sp.getXRot());
            } else {
                e.moveTo(bx, by, bz, e.getYRot(), e.getXRot());
            }
            e.setDeltaMovement(out.scale(0.5D).add(0.0D, 0.1D, 0.0D));
            e.hurtMarked = true;
            if (e instanceof LivingEntity) {
                sound(a.level, new Vec3(bx, by, bz), SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, 1.2F);
            }
        }
    }

    private static void apply(Active a, ServerPlayer caster) {
        if (a.age == 40) {
            sound(a.level, a.center, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 4.0F, 0.8F);
            sound(a.level, a.center, SoundEvents.LIGHTNING_BOLT_THUNDER, 3.0F, 0.8F);
            sound(a.level, a.center, SoundEvents.END_PORTAL_SPAWN, 3.0F, 1.4F);
        }
        if (a.age % 80 == 0) sound(a.level, a.center, SoundEvents.BEACON_AMBIENT, 2.0F, 0.6F);
        // the barrier checks every tick so nothing slips through between checks
        barrier(a, caster);
        if ((a.age & 1) != 0) return;

        float prog = Math.min(1f, a.age / 50f);
        double wave = RADIUS * (1.0D - Math.pow(1.0D - prog, 3.0D));
        double wave2 = wave * wave;
        boolean refresh = a.age % 10 == 0;
        AABB box = new AABB(a.center, a.center).inflate(wave);
        for (LivingEntity e : a.level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != caster && !e.isSpectator() && !(e instanceof Player cp && TrueOneAboveMod.isTheOne(cp)))) {
            if (e.position().distanceToSqr(a.center) > wave2) continue;
            if (e instanceof Mob mob) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
            if (refresh) {
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 255, false, false, false));
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 25, 255, false, false, false));
                if (e instanceof Player) {
                    e.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 25, 4, false, false, false));
                }
            }
        }
    }
}
