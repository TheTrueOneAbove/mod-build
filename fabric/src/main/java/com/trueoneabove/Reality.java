package com.trueoneabove;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
import com.trueoneabove.net.PacketDistributor;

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
        final int life;
        final double pullRange, captureR;
        /** Size relative to TheTrueOneAbove's rift. */
        final double scale;
        final Map<UUID, Capture> captured = new HashMap<>();
        /** Victims waiting to be sent through, a few a tick (sending a crowd at once froze the server for seconds). */
        final java.util.ArrayDeque<Entity> queue = new java.util.ArrayDeque<>();
        /** Where the crowd arrives, found once. */
        Vec3 arrive;
        /** How many blocks this hole has torn out of the ground. */
        int torn;
        int age;
        boolean ended;
        /** Where victims go; null only if nowhere is available. */
        final ServerLevel dest;

        Hole(ServerLevel level, Vec3 pos, UUID who, boolean lesser, double scale) {
            this.level = level;
            this.pos = pos;
            this.puncher = who;
            this.lesser = lesser;
            this.scale = scale;
            this.life = this.lesser ? 60 : 100;
            this.captureR = this.lesser ? 2.4D : 3.4D;
            // TheTrueOneAbove's reality break pulls from 64 blocks away
            this.pullRange = this.lesser ? 9.0D : PULL;
            this.dest = lesser ? Wonderland.jayrskyFor(level) : Wonderland.destinationFor(level, who);
            // start making the ground on the other side now, off the main thread, so nobody lands on a stall
            Wonderland.preload(this.dest, pos.x, pos.z);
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
        ServerLevel level = player.level();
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

        HOLES.add(new Hole(level, center, player.getUUID(), !full, full ? 1.0D : 0.62D));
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

    /** Wipes all static state. Called when a server starts or stops so nothing leaks between worlds. */
    public static void reset() {
        HOLES.clear();
        COOLDOWN.clear();
    }

    public static void forget(UUID id) { COOLDOWN.remove(id); }

    /** Most a single hole takes in at a time; past that, things are still pulled but not swallowed. */
    private static final int MAX_CAPTURED = Platform.ANDROID ? 24 : 40;
    /** Victims sent through per tick (players always go at once). */
    private static final int SEND_PER_TICK = Platform.ANDROID ? 2 : 4;

    private static void capture(Hole h, Entity e) {
        if (h.captured.containsKey(e.getUUID())) return;
        if (!(e instanceof Player) && h.captured.size() + h.queue.size() >= MAX_CAPTURED) return;
        h.captured.put(e.getUUID(), new Capture(e));
        if (e instanceof Player) Wonderland.preload(h.dest, e);
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> e),
                new Packets.Spaghetti(e.getId(), h.pos.x, h.pos.y, h.pos.z, spagTicks(h)));
        if (e instanceof LivingEntity) sound(h.level, e.position(), SoundEvents.ENDERMAN_TELEPORT, 1.2F, 0.45F);
    }

    private static int spagTicks(Hole h) { return SPAG_TICKS; }

    /** Players go through at once; everything else waits its turn in the hole's queue. */
    private static void swallow(Hole h, Entity e) {
        if (e instanceof Player) send(h, e);
        else if (!h.queue.contains(e)) h.queue.add(e);
    }

    private static void send(Hole h, Entity e) {
        // Sent through to the rift's dimension. Only if there is nowhere to go do living mobs die instead.
        boolean ok;
        if (e instanceof Player || h.dest == null) {
            ok = Wonderland.send(e, h.dest);
        } else {
            if (h.arrive == null) h.arrive = Wonderland.arrival(h.dest, h.pos.x, h.pos.z);
            var r = h.level.getRandom();
            ok = Wonderland.send(e, h.dest, h.arrive.add((r.nextDouble() - 0.5D) * 1.6D, 0.0D, (r.nextDouble() - 0.5D) * 1.6D));
        }
        if (!ok && h.dest == null && e instanceof LivingEntity le && !(e instanceof Player)) {
            le.hurt(h.level.damageSources().genericKill(), 10000.0F);
        }
    }

    /** Sends a few of the queued victims through, within a small time budget. */
    private static void drain(Hole h) {
        long t0 = System.nanoTime();
        for (int n = 0; n < SEND_PER_TICK && !h.queue.isEmpty() && System.nanoTime() - t0 < 6_000_000L; ) {
            Entity e = h.queue.poll();
            if (e == null || !e.isAlive() || e.level() != h.level) continue;
            send(h, e);
            n++;
        }
    }

    /**
     * The ground flows into the hole for as long as it's open: a few blocks a tick are torn out (up to 60 in all)
     * and every nearby client is told in one small packet, so it can animate them flying in.
     * No entities are made on the server. Unbreakable blocks, containers, fluids and the monolith stay put.
     */
    private static void tear(Hole h) {
        // on Android the built-in server shares the phone's CPU with the game itself: fewer blocks torn up
        int cap = Platform.ANDROID ? 36 : 60;
        if (h.lesser || h.age >= h.life - 14 || h.torn >= cap) return;
        int per = Platform.ANDROID ? 1 : 2;
        double r0 = 4.0D, r1 = 10.0D;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        var rnd = h.level.getRandom();
        long[] pos = new long[per];
        int[] state = new int[per];
        int n = 0;
        for (int tries = 0; tries < per * 6 && n < per; tries++) {
            double ax = rnd.nextGaussian(), ay = rnd.nextGaussian() * 0.6D - 0.35D, az = rnd.nextGaussian();
            double l = Math.sqrt(ax * ax + ay * ay + az * az) + 1e-6D, d = r0 + rnd.nextDouble() * (r1 - r0);
            p.set(Math.floor(h.pos.x + ax / l * d), Math.floor(h.pos.y + ay / l * d), Math.floor(h.pos.z + az / l * d));
            if (!h.level.isLoaded(p) || h.level.isOutsideBuildHeight(p) || Monolith.protects(h.level, p)) continue;
            BlockState st = h.level.getBlockState(p);
            if (st.isAir() || st.hasBlockEntity() || !st.getFluidState().isEmpty() || st.getDestroySpeed(h.level, p) < 0) continue;
            h.level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
            pos[n] = p.asLong();
            state[n] = Block.getId(st);
            n++;
        }
        if (n == 0) return;
        h.torn += n;
        if (n < per) { pos = java.util.Arrays.copyOf(pos, n); state = java.util.Arrays.copyOf(state, n); }
        final long[] fp = pos;
        final int[] fs = state;
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        h.pos.x, h.pos.y, h.pos.z, 160.0D + h.pullRange, h.level.dimension())),
                new Packets.Debris(h.pos.x, h.pos.y, h.pos.z, (float) h.captureR, fp, fs));
    }

    /** Called every server tick; cheap when there are no holes. */
    public static void tick() {
        if (HOLES.isEmpty()) return;
        Iterator<Hole> it = HOLES.iterator();
        while (it.hasNext()) {
            Hole h = it.next();
            h.age++;

            tear(h);
            if (h.age % 20 == 1) sound(h.level, h.pos, SoundEvents.PORTAL_AMBIENT, h.lesser ? 1.2F : 2.0F, 0.6F);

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
                    // only players need their motion pushed to them; everything else the server moves itself
                    if (e instanceof ServerPlayer) e.hurtMarked = true;
                    if (c.t >= spagTicks(h) || h.age >= h.life) {
                        ci.remove();
                        swallow(h, e);
                    }
                }
            }

            if (h.age < h.life - 14 && (h.age & 1) == 0) {
                AABB box = new AABB(h.pos, h.pos).inflate(h.pullRange);
                for (Entity e : h.level.getEntitiesOfClass(Entity.class, box,
                        e -> !e.isSpectator() && !(e instanceof HangingEntity))) {
                    if (h.captured.containsKey(e.getUUID())) continue;
                    Vec3 to = h.pos.subtract(e.position().add(0, e.getBbHeight() * 0.5D, 0));
                    double dist = to.length();
                    // TheTrueOneAbove, and whoever opened this rift, are never pulled but may step in on purpose.
                    if (e instanceof Player cp && (TrueOneAboveMod.isTheOne(cp) || cp.getUUID().equals(h.puncher))) {
                        if (dist < 2.2D && h.age > 8) capture(h, e);
                        continue;
                    }
                    if (dist < h.captureR) {
                        capture(h, e);
                    } else if (dist < h.pullRange) {
                        double k = 1.0D - dist / h.pullRange;
                        Vec3 pull = to.scale(1.0D / dist).scale((h.lesser ? 0.07D : 0.10D) + (h.lesser ? 0.28D : 0.45D) * k);
                        e.setDeltaMovement(e.getDeltaMovement().scale(0.8D).add(pull));
                        e.fallDistance = 0.0F;
                        if (e instanceof ServerPlayer) e.hurtMarked = true;
                    }
                }
            }

            if (!h.queue.isEmpty()) drain(h);

            if (h.age >= h.life) {
                if (!h.ended) {
                    h.ended = true;
                    sound(h.level, h.pos, SoundEvents.GENERIC_EXPLODE.value(), h.lesser ? 1.2F : 2.0F, 0.7F);
                    sound(h.level, h.pos, SoundEvents.END_GATEWAY_SPAWN, h.lesser ? 1.2F : 2.0F, 0.9F);
                    for (Capture c : h.captured.values()) if (c.e.isAlive() && c.e.level() == h.level) swallow(h, c.e);
                    h.captured.clear();
                }
                // the hole stays on the books until its queue has gone through (nothing new is pulled in)
                if (h.queue.isEmpty() || h.age > h.life + 400) it.remove();
            }
        }
    }
}
