package com.trueoneabove;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server side of the Right Shift "tear a hole in reality" punch. TheTrueOneAbove opens a full rift; someone holding
 * the Power of JayRSky opens a lesser one that always leads to JayRSky. Anything that reaches the centre is
 * spaghettified for a moment (stretched into the hole on every client) and then sent through.
 */
public final class Reality {
    private static final int MAX_HOLES = 4;
    /** Pull radius of the reality break and of the slash's black hole. */
    public static final double PULL = 64.0D;
    private static final double RANGE = 14.0D;
    public static final int SPAG_TICKS = 18;

    private static final class Capture {
        final Entity e;
        int t;

        Capture(Entity e) { this.e = e; }
    }

    private static final class Hole {
        final ServerLevel level;
        final Vec3 pos;
        final UUID puncher;
        final boolean lesser;
        /** The giant black hole a universe cut leaves behind: huge pull, swallows everyone, slasher included. */
        final boolean giant;
        final int life;
        final double pullRange, captureR;
        /** Size relative to TheTrueOneAbove's rift (the giant hole is sized to fit its slash). */
        final double scale;
        final Map<UUID, Capture> captured = new HashMap<>();
        /** Blocks torn out of the ground and flying in. */
        final List<FallingBlockEntity> debris = new ArrayList<>();
        int age;
        /** Where victims go; null only if nowhere is available. */
        final ServerLevel dest;

        Hole(ServerLevel level, Vec3 pos, UUID who, boolean lesser, boolean giant, double scale) {
            this.level = level;
            this.pos = pos;
            this.puncher = who;
            this.lesser = lesser && !giant;
            this.giant = giant;
            this.scale = scale;
            this.life = this.lesser ? 60 : giant ? 120 : 100;
            // the giant hole swallows at its own horizon (the visual horizon is 2.4 blocks at scale 1)
            this.captureR = this.lesser ? 2.4D : giant ? captureFor(scale) : 3.4D;
            // TheTrueOneAbove's reality break and the slash's black hole pull from 64 blocks away (further
            // for a mountain-size hole, whose own horizon is bigger than that)
            this.pullRange = this.lesser ? 9.0D : giant ? Math.max(PULL, this.captureR * 1.6D) : PULL;
            this.dest = lesser ? Wonderland.jayrskyFor(level) : Wonderland.destinationFor(level, who);
        }
    }

    private static final List<Hole> HOLES = new ArrayList<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    private Reality() {}

    private static void sound(ServerLevel level, Vec3 p, SoundEvent e, float vol, float pitch) {
        level.playSound(null, p.x, p.y, p.z, e, SoundSource.PLAYERS, vol, pitch);
    }

    public static void punch(ServerPlayer player) {
        boolean full = TrueOneAboveMod.isTheOne(player);
        // Only TheTrueOneAbove can break reality. JayRSky cuts the universe instead (see UniverseCut).
        if (!full) return;
        ServerLevel level = player.serverLevel();
        // Per-server tick counter: unlike level.getGameTime() it can't carry over from another world.
        long now = level.getServer().getTickCount();
        Long last = COOLDOWN.get(player.getUUID());
        if (last != null && now >= last && now - last < (full ? 20 : 60)) return;
        COOLDOWN.put(player.getUUID(), now);

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(RANGE));

        BlockHitResult blockHit = level.clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double blockDist = blockHit.getType() == HitResult.Type.MISS ? RANGE : eye.distanceTo(blockHit.getLocation());

        AABB box = player.getBoundingBox().expandTowards(look.scale(RANGE)).inflate(1.0D);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(player, eye, end, box,
                e -> !e.isSpectator() && e.isPickable() && e != player, RANGE * RANGE);

        Vec3 center;
        if (entityHit != null && eye.distanceTo(entityHit.getLocation()) <= blockDist) {
            center = entityHit.getEntity().getBoundingBox().getCenter();
        } else if (blockHit.getType() != HitResult.Type.MISS) {
            center = blockHit.getLocation().subtract(look.scale(1.6D));
        } else {
            center = eye.add(look.scale(6.0D));
        }

        player.swing(InteractionHand.MAIN_HAND, true);

        HOLES.add(new Hole(level, center, player.getUUID(), !full, false, full ? 1.0D : 0.62D));
        com.trueoneabove.compat.DistantHorizonsCompat.busy(full ? 110 : 70);
        if (HOLES.size() > MAX_HOLES) HOLES.remove(0);

        // Initial shockwave: nobody is hurt, everything nearby is thrown outward before the hole drags it in.
        AABB blast = new AABB(center, center).inflate(full ? 6.0D : 3.5D);
        for (Entity e : level.getEntitiesOfClass(Entity.class, blast, e -> e != player && e instanceof LivingEntity)) {
            Vec3 away = e.position().subtract(center);
            if (away.lengthSqr() > 1.0E-4D) {
                Vec3 d = away.normalize().scale(full ? 1.1D : 0.6D);
                e.setDeltaMovement(d.x, full ? 0.45D : 0.25D, d.z);
                e.hurtMarked = true;
            }
        }

        TrueOneAboveMod.PACKET_HANDLER.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        center.x, center.y, center.z, 192.0D, level.dimension())),
                new Packets.RealityBreak(center.x, center.y, center.z, player.getUUID(), full ? 0 : 1, full ? 1.0F : 0.62F));

        float v = full ? 1.0F : 0.55F;
        sound(level, center, SoundEvents.GLASS_BREAK, 4.0F * v, 0.6F);
        sound(level, center, SoundEvents.WARDEN_SONIC_BOOM, 3.0F * v, full ? 0.8F : 1.2F);
        if (full) sound(level, center, SoundEvents.LIGHTNING_BOLT_THUNDER, 3.0F, 0.7F);
        sound(level, center, SoundEvents.END_PORTAL_SPAWN, 2.0F * v, 1.8F);
    }

    /**
     * Every universe cut tears a giant black hole partway along the cut. It drags in everything nearby,
     * the one who swung included, and sends it all through to Wonderland (or home, if already there).
     */
    private static double captureFor(double scale) { return Math.max(4.0D, 2.9D * scale); }

    public static void slashHole(ServerPlayer player, Vec3 origin, Vec3 forward, double len, double cutHeight) {
        ServerLevel level = player.serverLevel();
        // sized to fit the slash: the accretion disc (3.4 horizons wide) spans the cut's full height,
        // which makes it the size of a mountain
        double scale = Math.max(2.5D, Math.min(24.0D, cutHeight / (2.4D * 3.4D)));
        // in the middle of the cut, but never so close that the one who swung starts inside it: they get
        // dragged in instead
        double dist = Math.max(len * 0.5D, captureFor(scale) * 1.3D + 4.0D);
        Vec3 center = origin.add(forward.scale(dist));
        HOLES.add(new Hole(level, center, player.getUUID(), false, true, scale));
        if (HOLES.size() > MAX_HOLES) HOLES.remove(0);
        TrueOneAboveMod.PACKET_HANDLER.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        center.x, center.y, center.z, 256.0D, level.dimension())),
                new Packets.RealityBreak(center.x, center.y, center.z, player.getUUID(), 2, (float) scale));
        sound(level, center, SoundEvents.WARDEN_SONIC_BOOM, 4.0F, 0.5F);
        sound(level, center, SoundEvents.END_PORTAL_SPAWN, 3.0F, 0.6F);
        sound(level, center, SoundEvents.LIGHTNING_BOLT_THUNDER, 3.0F, 0.5F);
    }

    /** Wipes all static state. Called when a server starts or stops so nothing leaks between worlds. */
    public static void reset() {
        for (Hole h : HOLES) for (FallingBlockEntity fb : h.debris) if (fb.isAlive()) fb.discard();
        HOLES.clear();
        COOLDOWN.clear();
    }

    public static void forget(UUID id) { COOLDOWN.remove(id); }

    private static void capture(Hole h, Entity e) {
        if (h.captured.containsKey(e.getUUID())) return;
        h.captured.put(e.getUUID(), new Capture(e));
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> e),
                new Packets.Spaghetti(e.getId(), h.pos.x, h.pos.y, h.pos.z, spagTicks(h)));
        if (e instanceof LivingEntity) sound(h.level, e.position(), SoundEvents.ENDERMAN_TELEPORT, 1.2F, 0.45F);
    }

    private static int spagTicks(Hole h) { return h.giant ? 30 : SPAG_TICKS; }

    private static void swallow(Hole h, Entity e) {
        // Sent through to the rift's dimension. Only if there is nowhere to go do living mobs die instead.
        if (!Wonderland.send(e, h.dest) && h.dest == null && e instanceof LivingEntity le && !(e instanceof Player)) {
            le.hurt(h.level.damageSources().genericKill(), 10000.0F);
        }
    }

    /**
     * The ground flows into the hole for as long as it's open: every tick a few blocks around it are torn loose
     * and fly in as falling blocks (no gravity, no collisions) that vanish when they reach the horizon.
     * Unbreakable blocks, containers, fluids and the JayRSky monolith stay put.
     */
    private static void tear(Hole h) {
        if (h.lesser || h.age >= h.life - 14) return;
        int per = h.giant ? 10 : 2, cap = h.giant ? 220 : 50;
        double r0 = h.giant ? h.captureR * 0.8D : 4.0D;
        double r1 = h.giant ? Math.max(r0 + 6.0D, Math.min(h.pullRange, h.captureR * 2.2D)) : 10.0D;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        var rnd = h.level.random;
        for (int i = 0, tries = 0; i < per && tries < per * 6 && h.debris.size() < cap; tries++) {
            double ax = rnd.nextGaussian(), ay = rnd.nextGaussian() * 0.6D - 0.35D, az = rnd.nextGaussian();
            double l = Math.sqrt(ax * ax + ay * ay + az * az) + 1e-6D, d = r0 + rnd.nextDouble() * (r1 - r0);
            p.set(Math.floor(h.pos.x + ax / l * d), Math.floor(h.pos.y + ay / l * d), Math.floor(h.pos.z + az / l * d));
            if (!h.level.isLoaded(p) || h.level.isOutsideBuildHeight(p) || Monolith.protects(h.level, p)) continue;
            BlockState st = h.level.getBlockState(p);
            if (st.isAir() || st.hasBlockEntity() || !st.getFluidState().isEmpty() || st.getDestroySpeed(h.level, p) < 0) continue;
            FallingBlockEntity fb = FallingBlockEntity.fall(h.level, p.immutable(), st);
            fb.setNoGravity(true);
            fb.noPhysics = true;
            Vec3 to = h.pos.subtract(fb.position()).normalize();
            fb.setDeltaMovement(to.scale(0.25D).add(0.0D, 0.35D, 0.0D));
            h.debris.add(fb);
            i++;
        }
        // steer the debris in, spiralling, and let the horizon eat it
        Iterator<FallingBlockEntity> di = h.debris.iterator();
        while (di.hasNext()) {
            FallingBlockEntity fb = di.next();
            if (!fb.isAlive()) { di.remove(); continue; }
            Vec3 to = h.pos.subtract(fb.position());
            double dist = to.length();
            if (dist < h.captureR * 0.55D) { fb.discard(); di.remove(); continue; }
            Vec3 dir = to.scale(1.0D / dist);
            Vec3 swirl = dir.cross(new Vec3(0, 1, 0)).scale(0.25D);
            double sp = 0.25D + 0.9D * Math.min(1.0D, 6.0D / dist);
            fb.setDeltaMovement(fb.getDeltaMovement().scale(0.75D).add(dir.scale(sp * 0.35D)).add(swirl.scale(0.2D)));
            fb.hurtMarked = true;
        }
    }

    /** Called every server tick; cheap when there are no holes. */
    public static void tick() {
        if (HOLES.isEmpty()) return;
        Iterator<Hole> it = HOLES.iterator();
        while (it.hasNext()) {
            Hole h = it.next();
            h.age++;

            tear(h);
            if (h.age % 20 == 1) sound(h.level, h.pos, SoundEvents.PORTAL_AMBIENT, h.lesser ? 1.2F : h.giant ? 3.5F : 2.0F, h.giant ? 0.4F : 0.6F);

            // spaghettification in progress: drag into the centre, then send through
            if (!h.captured.isEmpty()) {
                Iterator<Capture> ci = h.captured.values().iterator();
                while (ci.hasNext()) {
                    Capture c = ci.next();
                    c.t++;
                    Entity e = c.e;
                    if (!e.isAlive() || e.level() != h.level) { ci.remove(); continue; }
                    Vec3 to = h.pos.subtract(e.position().add(0, e.getBbHeight() * 0.5D, 0));
                    // slow at first (the tide takes hold), then it accelerates into the hole
                    double kk = Math.min(1.0D, c.t / (double) spagTicks(h));
                    e.setDeltaMovement(to.scale(0.04D + 0.2D * kk * kk));
                    e.fallDistance = 0.0F;
                    e.hurtMarked = true;
                    if (c.t >= spagTicks(h) || h.age >= h.life) {
                        ci.remove();
                        swallow(h, e);
                    }
                }
            }

            if (h.age < h.life - 14 && (h.age & 1) == 0) {
                AABB box = new AABB(h.pos, h.pos).inflate(h.pullRange);
                for (Entity e : h.level.getEntitiesOfClass(Entity.class, box,
                        e -> !e.isSpectator() && !(e instanceof HangingEntity) && !(e instanceof FallingBlockEntity))) {
                    if (h.captured.containsKey(e.getUUID())) continue;
                    Vec3 to = h.pos.subtract(e.position().add(0, e.getBbHeight() * 0.5D, 0));
                    double dist = to.length();
                    // TheTrueOneAbove, and whoever opened this rift, are never pulled but may step in on purpose.
                    if (!h.giant && e instanceof Player cp && (TrueOneAboveMod.isTheOne(cp) || cp.getUUID().equals(h.puncher))) {
                        if (dist < 2.2D && h.age > 8) capture(h, e);
                        continue;
                    }
                    if (dist < h.captureR) {
                        capture(h, e);
                    } else if (dist < h.pullRange) {
                        double k = 1.0D - dist / h.pullRange;
                        Vec3 pull = to.scale(1.0D / dist).scale(h.giant ? 0.12D + 0.55D * k
                                : (h.lesser ? 0.07D : 0.10D) + (h.lesser ? 0.28D : 0.45D) * k);
                        e.setDeltaMovement(e.getDeltaMovement().scale(0.8D).add(pull));
                        e.fallDistance = 0.0F;
                        e.hurtMarked = true;
                    }
                }
            }

            if (h.age >= h.life) {
                sound(h.level, h.pos, SoundEvents.GENERIC_EXPLODE, h.lesser ? 1.2F : 2.0F, 0.7F);
                sound(h.level, h.pos, SoundEvents.END_GATEWAY_SPAWN, h.lesser ? 1.2F : 2.0F, 0.9F);
                for (Capture c : h.captured.values()) if (c.e.isAlive() && c.e.level() == h.level) swallow(h, c.e);
                h.captured.clear();
                for (FallingBlockEntity fb : h.debris) if (fb.isAlive()) fb.discard();
                h.debris.clear();
                it.remove();
            }
        }
    }
}
