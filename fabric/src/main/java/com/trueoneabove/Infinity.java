package com.trueoneabove;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Infinity (Gojo's Limitless): an invisible field round the holder. Anything moving towards them slows the closer it
 * gets, its approach speed falling smoothly to nothing at {@link #GAP} blocks from their body, so it never touches.
 * Only the speed towards the holder is taken; anything moving sideways or away is left alone.
 *
 * On for the account (once awake) and for anyone holding the Power of JayRSky; {@code /trueoneabove infinity} turns it
 * off and on. Nothing is drawn: it is meant to be felt, and an entity scan once a tick is all it costs.
 */
public final class Infinity {
    private Infinity() {}

    /** Where the field starts, measured from the holder's body (blocks). */
    public static final double REACH = 6.0D;
    /** Where things stop: this far from the holder's body (outside any melee reach). */
    public static final double GAP = 1.7D;
    private static final String OFF = "trueoneabove_infinity_off";

    public static boolean enabled(Player p) {
        return !com.trueoneabove.PlayerData.get(p).getBooleanOr(OFF, false);
    }

    public static boolean toggle(Player p) {
        boolean now = !enabled(p);
        com.trueoneabove.PlayerData.get(p).putBoolean(OFF, !now);
        return now;
    }

    /** Whether the field is up round p right now. */
    public static boolean active(Player p) {
        return p != null && p.isAlive() && !p.isSpectator() && enabled(p) && TrueOneAboveMod.isChosen(p);
    }

    /** Called every server tick for every player. */
    public static void tick(ServerPlayer p) {
        if (!active(p)) return;
        Vec3 c = p.getBoundingBox().getCenter();
        double half = p.getBbWidth() * 0.5D;
        AABB box = p.getBoundingBox().inflate(REACH + 2.0D);
        List<Entity> near = p.level().getEntities(p, box, e -> affects(p, e));
        for (Entity e : near) {
            Vec3 v = e.getDeltaMovement();
            if (v.lengthSqr() < 1.0E-8D) continue;
            Vec3 d = c.subtract(e.getBoundingBox().getCenter());
            double dist = d.length();
            if (dist < 1.0E-4D) continue;
            Vec3 n = d.scale(1.0D / dist);
            double approach = v.dot(n);
            if (approach <= 0.0D) continue;
            // distance between the two bodies, not their centres
            double gap = dist - half - e.getBbWidth() * 0.5D;
            double f = Math.min(1.0D, Math.max(0.0D, (gap - GAP) / (REACH - GAP)));
            // squared, so the slowing is gentle far out and total at the edge
            double keep = f * f;
            double allowed = approach * keep;
            // a thing already inside the gap is held, not pulled back
            e.setDeltaMovement(v.subtract(n.scale(approach - allowed)));
        }
    }

    private static boolean affects(Player owner, Entity e) {
        if (e == owner || !e.isAlive() || e.isSpectator()) return false;
        if (e instanceof ItemEntity || e instanceof ExperienceOrb) return false;
        if (e instanceof Player) return false; // players move on their own client: they are stopped by the damage rule below
        if (e.isPassengerOfSameVehicle(owner) || owner.hasPassenger(e)) return false;
        return !(e instanceof OwnableEntity pet && owner.getUUID().equals((pet.getOwnerReference() == null ? null : pet.getOwnerReference().getUUID())));
    }

    /** True if this blow is something Infinity stops: it came from a body (a mob, a player, an arrow) close to the holder. */
    public static boolean blocks(Player p, DamageSource src) {
        if (!active(p)) return false;
        Entity direct = src.getDirectEntity();
        if (direct == null || direct == p) return false;
        return direct.distanceTo(p) < REACH + 2.0F;
    }
}
