package com.trueoneabove;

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

/** Server side of the Right Shift "tear a hole in reality" punch. */
public final class Reality {
    private static final int LIFE = 100;
    private static final int MAX_HOLES = 4;
    private static final double RANGE = 14.0D;
    private static final double PULL_RANGE = 16.0D;

    private static final class Hole {
        final ServerLevel level;
        final Vec3 pos;
        int age;
        /** Where victims go; null if wonderland.jar isn't installed. */
        ServerLevel dest;

        Hole(ServerLevel level, Vec3 pos, UUID who) {
            this.level = level;
            this.pos = pos;
            this.dest = Wonderland.destinationFor(level, who);
        }
    }

    private static final List<Hole> HOLES = new ArrayList<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    private Reality() {}

    private static void sound(ServerLevel level, Vec3 p, SoundEvent e, float vol, float pitch) {
        level.playSound(null, p.x, p.y, p.z, e, SoundSource.PLAYERS, vol, pitch);
    }

    public static void punch(ServerPlayer player) {
        if (!TrueOneAboveMod.isChosen(player)) return;
        ServerLevel level = player.serverLevel();
        // Per-server tick counter: unlike level.getGameTime() it can't carry over from another world.
        long now = level.getServer().getTickCount();
        Long last = COOLDOWN.get(player.getUUID());
        if (last != null && now >= last && now - last < 20) return;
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

        HOLES.add(new Hole(level, center, player.getUUID()));
        if (HOLES.size() > MAX_HOLES) HOLES.remove(0);

        // Initial shockwave: nobody is hurt, everything nearby is thrown outward before the hole drags it in.
        AABB blast = new AABB(center, center).inflate(6.0D);
        for (Entity e : level.getEntitiesOfClass(Entity.class, blast, e -> e != player && e instanceof LivingEntity)) {
            Vec3 away = e.position().subtract(center);
            if (away.lengthSqr() > 1.0E-4D) {
                Vec3 d = away.normalize().scale(1.1D);
                e.setDeltaMovement(d.x, 0.45D, d.z);
                e.hurtMarked = true;
            }
        }

        TrueOneAboveMod.PACKET_HANDLER.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        center.x, center.y, center.z, 192.0D, level.dimension())),
                new Packets.RealityBreak(center.x, center.y, center.z, player.getUUID()));

        sound(level, center, SoundEvents.GLASS_BREAK, 4.0F, 0.6F);
        sound(level, center, SoundEvents.WARDEN_SONIC_BOOM, 3.0F, 0.8F);
        sound(level, center, SoundEvents.LIGHTNING_BOLT_THUNDER, 3.0F, 0.7F);
        sound(level, center, SoundEvents.END_PORTAL_SPAWN, 2.0F, 1.8F);
    }

    /** Wipes all static state. Called when a server starts or stops so nothing leaks between worlds. */
    public static void reset() {
        HOLES.clear();
        COOLDOWN.clear();
    }

    public static void forget(UUID id) { COOLDOWN.remove(id); }

    /** Called every server tick; cheap when there are no holes. */
    public static void tick() {
        if (HOLES.isEmpty()) return;
        Iterator<Hole> it = HOLES.iterator();
        while (it.hasNext()) {
            Hole h = it.next();
            h.age++;

            if (h.age % 20 == 1) sound(h.level, h.pos, SoundEvents.PORTAL_AMBIENT, 2.0F, 0.6F);

            if (h.age < 86 && (h.age & 1) == 0) {
                AABB box = new AABB(h.pos, h.pos).inflate(PULL_RANGE);
                for (Entity e : h.level.getEntitiesOfClass(Entity.class, box,
                        e -> !e.isSpectator() && !(e instanceof HangingEntity))) {
                    Vec3 to = h.pos.subtract(e.position().add(0, e.getBbHeight() * 0.5D, 0));
                    double dist = to.length();
                    // The chosen one is never pulled or hurt, but may step into the rift on purpose.
                    if (e instanceof Player cp && TrueOneAboveMod.isChosen(cp)) {
                        if (dist < 2.2D && h.age > 8) Wonderland.send(e, h.dest);
                        continue;
                    }
                    if (dist < 3.2D) {
                        // Swallowed: everything (mobs, items, players, projectiles) is sent through. Only if
                        // wonderland.jar is missing do living mobs die instead.
                        if (!Wonderland.send(e, h.dest) && h.dest == null && e instanceof LivingEntity le
                                && !(e instanceof Player)) {
                            le.hurt(h.level.damageSources().genericKill(), 10000.0F);
                        }
                    } else if (dist < PULL_RANGE) {
                        double k = 1.0D - dist / PULL_RANGE;
                        Vec3 pull = to.scale(1.0D / dist).scale(0.10D + 0.45D * k);
                        Vec3 v = e.getDeltaMovement().scale(0.8D).add(pull);
                        e.setDeltaMovement(v);
                        e.fallDistance = 0.0F;
                        e.hurtMarked = true;
                    }
                }
            }

            if (h.age >= LIFE) {
                sound(h.level, h.pos, SoundEvents.GENERIC_EXPLODE, 2.0F, 0.7F);
                sound(h.level, h.pos, SoundEvents.END_GATEWAY_SPAWN, 2.0F, 0.9F);
                it.remove();
            }
        }
    }
}
