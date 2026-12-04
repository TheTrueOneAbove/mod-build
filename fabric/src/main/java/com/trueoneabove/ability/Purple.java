package com.trueoneabove.ability;

import com.trueoneabove.Sfx;
import com.trueoneabove.Crater;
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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Purple (ported from God Wand's Blue and Red, on one key): hold Alt and Blue forms ahead of you, following your aim,
 * dragging everything near into its core and eating the ground round it; let go and it stays where it is. With your
 * Blue out, hold Alt again for Red and let go to fire it: if Red runs into Blue they make Hollow Purple (the full one
 * when Blue was ready and Red fully charged: Blue and Red rise and circle, merge, and a sphere of the world is erased;
 * otherwise a smaller purple where Blue was). Keep holding Red past full and Blue folds back into your hand: let go and
 * a purple shot bores straight through everything.
 */
public final class Purple extends Power {
    public static final int FX_BLUE = 0, FX_BLUE_END = 1, FX_EAT = 2, FX_RED_CHARGE = 3, FX_RED_FULL = 4, FX_RED_FIRE = 5,
            FX_RED_END = 6, FX_SMALL = 7, FX_PURPLE = 8, FX_LIFT = 9, FX_SHOT_FORM = 10, FX_SHOT_FIRE = 11, FX_SHOT_END = 12,
            FX_CANCEL = 13, FX_STRIKE = 14;
    /** FX_BLUE's state bits. */
    public static final int HELD = 1, READY = 2;
    /** FX_BLUE_END's reasons. */
    public static final int GONE = 0, TO_HAND = 1, MERGED = 2;

    // Blue
    public static final double BLUE_DISTANCE = 8.0D, PULL_RADIUS = 8.0D, EAT_RADIUS = 5.0D, CORE_RADIUS = 3.0D;
    public static final int BLUE_CHARGE = 160, BLUE_LIFE = 160, BLUE_LIFE_UNREADY = 80, CORE_PERIOD = 5;
    private static final float CORE_DAMAGE = 20.0F, READY_DAMAGE = 50.0F;
    private static final int READY_KILLS = 3, EAT_CAP = Platform.ANDROID ? 80 : 200;
    // Red
    public static final int RED_MIN = 6, RED_FULL = 50;
    public static final double RED_SPEED = 3.0D, RED_RANGE = 100.0D, RED_HIT = 2.0D, MEET = 6.0D;
    private static final float RED_DAMAGE = 500.0F;
    // Hollow Purple
    public static final int STRIKES = 22, SWIRL_END = 116, MERGE = 194, VOID_END = 202, DETONATE = 300, CINEMATIC = 412, END = 498;
    public static final double RISE = 16.0D;
    public static final int RADIUS = Platform.ANDROID ? 24 : 40;
    private static final int LIFT_CAP = Platform.ANDROID ? 32 : 48;
    private static final float PURPLE_DAMAGE = 9999.0F;
    // the smaller purple
    public static final int SMALL_BOOM = 50, SMALL_END = 100;
    // the shot
    public static final int SHOT_START = 100, SHOT_FORM = 50;
    public static final double SHOT_SPEED = 1.6D, SHOT_RANGE = 90.0D, SHOT_RADIUS = 2.0D, SHOT_AHEAD = 2.4D;
    private static final int SHOT_CARVE = 3;

    // ------------------------------------------------------------------ God Wand's BlueRedRules

    public static float redPower(int charged) {
        return 0.2F + 0.8F * Math.min(1.0F, charged / (float) RED_FULL);
    }

    public static float smallPower(float credited, int kills) {
        return 0.4F + 0.4F * Mth.clamp(Math.max(credited / READY_DAMAGE, kills / (float) READY_KILLS), 0.0F, 1.0F);
    }

    public static int smallRadius(float power) {
        return Math.max(4, Math.round((Platform.ANDROID ? 12.0F : 16.0F) * power));
    }

    public static double redCrater(float power) {
        return Math.max(2.0D, 5.0D * (0.5D + 0.5D * power));
    }

    /** Where the i-th strike (or lifted block) lands round the purple, as (dx, dz) within reach. */
    public static double[] offset(int i, double reach) {
        double a = i * 2.399963229728653D + (hash(i * 7919L) - 0.5D) * 0.6D;
        double d = reach * (0.25D + 0.75D * Math.sqrt(hash(i * 104729L + 3L)));
        return new double[]{Math.cos(a) * d, Math.sin(a) * d};
    }

    /** 0..1 from any number. */
    public static double hash(long v) {
        v ^= v >>> 33;
        v *= 0xff51afd7ed558ccdL;
        v ^= v >>> 33;
        v *= 0xc4ceb9fe1a85ec53L;
        v ^= v >>> 33;
        return (v >>> 40) / (double) (1L << 24);
    }

    // ------------------------------------------------------------------ state

    private static final class Blue {
        final ServerLevel level;
        final UUID owner;
        final int entity;
        Vec3 pos, vel = Vec3.ZERO;
        int age, life, kills, eaten;
        boolean held = true, ready;
        float credited;

        Blue(ServerLevel level, UUID owner, int entity, Vec3 pos) {
            this.level = level; this.owner = owner; this.entity = entity; this.pos = pos;
        }
    }

    private static final class Red {
        final ServerLevel level;
        final UUID owner;
        final int entity;
        final Vec3 start;
        int charged;
        boolean fired, full, shot, released;
        long shotAt;
        float power;
        Vec3 pos, dir;
        double travelled;

        Red(ServerLevel level, UUID owner, int entity, Vec3 start) { this.level = level; this.owner = owner; this.entity = entity; this.start = start; }
    }

    private static final class Hollow {
        final ServerLevel level;
        final UUID owner;
        final int entity;
        final boolean full;
        final Vec3 center, anchor;
        final float power;
        final int radius;
        int age, lifted;

        Hollow(ServerLevel level, UUID owner, int entity, boolean full, Vec3 center, Vec3 anchor, float power, int radius) {
            this.level = level; this.owner = owner; this.entity = entity; this.full = full; this.center = center;
            this.anchor = anchor; this.power = power; this.radius = radius;
        }
    }

    private static final class Shot {
        final ServerLevel level;
        final UUID owner;
        final int entity;
        final Vec3 dir;
        Vec3 pos;
        double travelled, carved = -99.0D;
        final Set<UUID> struck = new HashSet<>();

        Shot(ServerLevel level, UUID owner, int entity, Vec3 pos, Vec3 dir) {
            this.level = level; this.owner = owner; this.entity = entity; this.pos = pos; this.dir = dir;
        }
    }

    private final Map<UUID, Blue> blues = new HashMap<>();
    private final Map<UUID, Red> reds = new HashMap<>();
    private final List<Hollow> hollows = new ArrayList<>();
    private final List<Shot> shots = new ArrayList<>();
    private final Map<UUID, Long> safeLanding = new HashMap<>();

    /** The ground under the caster may have just gone: no fall damage for the next few seconds. */
    private void land(ServerPlayer p, Vec3 at, double r) {
        if (p != null && p.position().distanceToSqr(at) < (r + 4.0D) * (r + 4.0D)) safeLanding.put(p.getUUID(), p.level().getGameTime() + 100L);
    }

    private Hollow hollowOf(UUID u) {
        for (Hollow h : hollows) if (h.full && h.owner.equals(u)) return h;
        return null;
    }

    // ------------------------------------------------------------------ input

    @Override
    public void press(ServerPlayer p) {
        UUID u = p.getUUID();
        ServerLevel lvl = p.level();
        Blue b = blues.get(u);
        if (b == null) {
            if (hollowOf(u) != null || reds.containsKey(u) || p.isPassenger()) return;
            if (!Abilities.ready(p, Ability.PURPLE)) return;
            b = new Blue(lvl, u, p.getId(), aim(p));
            blues.put(u, b);
            lvl.playSound(null, b.pos.x, b.pos.y, b.pos.z, Sfx.POWER_UP.get(), SoundSource.PLAYERS, 1.4F, Sfx.p(1.6F));
            lvl.playSound(null, b.pos.x, b.pos.y, b.pos.z, Sfx.GW_BLUE_APPEAR.get(), SoundSource.PLAYERS, 5.0F, 1.0F);
            broadcast(b);
            return;
        }
        if (b.held || reds.containsKey(u) || b.level != lvl) return;
        Red r = new Red(lvl, u, p.getId(), p.position());
        reds.put(u, r);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.GW_RED_FORMATION.get(), SoundSource.PLAYERS, 6.0F, 1.0F);
        Abilities.fx(lvl, p.position(), 128.0D, new Packets.AbilityFx(Ability.PURPLE, FX_RED_CHARGE, p.getId(), p.position()));
    }

    @Override
    public void hold(ServerPlayer p, int held) {
        Red r = reds.get(p.getUUID());
        if (r == null || r.fired) return;
        ServerLevel lvl = r.level;
        r.charged = held;
        if (held % 6 == 0 && held < RED_FULL) {
            lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.FLAME.get(), SoundSource.PLAYERS, 0.6F, Sfx.p(1.0F + held / 50.0F));
        }
        if (held == RED_FULL) {
            r.full = true;
            lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.SURGE.get(), SoundSource.PLAYERS, 1.2F, Sfx.p(1.4F));
            p.sendSystemMessage(Component.literal("§cRed§7: full. Let go to fire, or keep holding to fold Blue into your hand"), true);
            Abilities.fx(lvl, p.position(), 128.0D, new Packets.AbilityFx(Ability.PURPLE, FX_RED_FULL, p.getId(), p.position()));
        }
        if (held == SHOT_START) {
            Blue b = blues.get(p.getUUID());
            if (b == null) return;
            // Blue comes home: the two fold together in the hand
            removeBlue(b, TO_HAND);
            r.shot = true;
            r.shotAt = lvl.getGameTime();
            lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.GW_PURPLE_FORMATION.get(), SoundSource.PLAYERS, 8.0F, 1.0F);
            p.sendSystemMessage(Component.literal("§5Purple§7 forming..."), true);
            Abilities.fx(lvl, p.position(), 160.0D, new Packets.AbilityFx(Ability.PURPLE, FX_SHOT_FORM, p.getId(), p.position()));
        }
        if (r.shot && held == SHOT_START + SHOT_FORM) {
            lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.PULSE.get(), SoundSource.PLAYERS, 1.5F, Sfx.p(0.6F));
            p.sendSystemMessage(Component.literal("§5Purple§7: let go"), true);
        }
    }

    @Override
    public void release(ServerPlayer p, int held) {
        UUID u = p.getUUID();
        Blue b = blues.get(u);
        if (b != null && b.held) {
            b.held = false;
            b.life = b.ready ? BLUE_LIFE : BLUE_LIFE_UNREADY;
            b.vel = b.vel.add(p.getLookAngle().scale(0.5D));
            b.level.playSound(null, b.pos.x, b.pos.y, b.pos.z, Sfx.CHIME.get(), SoundSource.PLAYERS, 1.5F, Sfx.p(0.5F));
            if (p.isAlive()) {
                p.sendSystemMessage(Component.literal(b.ready ? "§9Blue§7 stays. Hold Alt for §cRed§7 and fire it into Blue"
                        : "§9Blue§7 (not ready) stays a moment. Hold Alt for §cRed"), true);
            }
            broadcast(b);
            return;
        }
        Red r = reds.get(u);
        if (r == null || r.fired) return;
        if (!p.isAlive()) {
            cancelRed(r);
            return;
        }
        if (r.shot) {
            r.released = true;
            return;
        }
        if (held < RED_MIN) {
            cancelRed(r);
            p.sendSystemMessage(Component.literal("§7Red: hold Alt a moment longer"), true);
            return;
        }
        r.charged = held;
        r.full = held >= RED_FULL;
        r.power = redPower(held);
        r.fired = true;
        r.dir = p.getLookAngle().normalize();
        r.pos = p.getEyePosition().add(r.dir.scale(1.5D));
        ServerLevel lvl = r.level;
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.GW_RED_FIRE.get(), SoundSource.PLAYERS, 8.0F, 1.0F);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.FIREBALL.get(), SoundSource.PLAYERS, 0.8F, Sfx.p(0.7F + 0.6F * r.power));
        Abilities.fx(lvl, r.pos, 200.0D, new Packets.AbilityFx(Ability.PURPLE, FX_RED_FIRE, p.getId(), r.pos,
                (float) r.dir.x, (float) r.dir.y, (float) r.dir.z, r.power));
    }

    private void cancelRed(Red r) {
        reds.remove(r.owner);
        Abilities.fx(r.level, r.start, 160.0D, new Packets.AbilityFx(Ability.PURPLE, FX_CANCEL, r.entity, r.start));
    }

    // ------------------------------------------------------------------ every tick

    @Override
    public void tick(MinecraftServer server) {
        if (!safeLanding.isEmpty()) {
            long now = server.overworld().getGameTime();
            safeLanding.values().removeIf(until -> until < now - 1200L);
        }
        if (!blues.isEmpty()) {
            for (Blue b : new ArrayList<>(blues.values())) tickBlue(b, server.getPlayerList().getPlayer(b.owner));
        }
        if (!reds.isEmpty()) {
            for (Red r : new ArrayList<>(reds.values())) tickRed(r, server.getPlayerList().getPlayer(r.owner));
        }
        if (!hollows.isEmpty()) {
            Iterator<Hollow> it = hollows.iterator();
            while (it.hasNext()) {
                Hollow h = it.next();
                if (tickHollow(h, server.getPlayerList().getPlayer(h.owner))) it.remove();
            }
        }
        if (!shots.isEmpty()) {
            Iterator<Shot> it = shots.iterator();
            while (it.hasNext()) {
                Shot s = it.next();
                if (tickShot(s, server.getPlayerList().getPlayer(s.owner))) it.remove();
            }
        }
    }

    @Override
    public boolean protects(Player p, DamageSource src) {
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        Hollow h = hollowOf(p.getUUID());
        if (h != null && h.level == p.level()) {
            if (h.age < CINEMATIC) return true;
            if (src.is(DamageTypeTags.IS_FALL)) return true;
        }
        Long safe = safeLanding.get(p.getUUID());
        return safe != null && src.is(DamageTypeTags.IS_FALL) && p.level().getGameTime() < safe;
    }

    // ------------------------------------------------------------------ Blue

    /** Eight blocks ahead of the eyes, or short of whatever's in the way. */
    private static Vec3 aim(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        Vec3 to = eye.add(look.scale(BLUE_DISTANCE));
        BlockHitResult hit = p.level().clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.BLOCK) {
            Vec3 h = hit.getLocation().subtract(look.scale(1.5D));
            return h.distanceToSqr(eye) < 4.0D ? eye.add(look.scale(2.0D)) : h;
        }
        return to;
    }

    private void tickBlue(Blue b, ServerPlayer owner) {
        boolean here = owner != null && owner.isAlive() && owner.level() == b.level && !owner.isSpectator();
        if (!here) {
            removeBlue(b, GONE);
            return;
        }
        b.age++;
        ServerLevel lvl = b.level;
        if (b.held) {
            Vec3 next = b.pos.add(aim(owner).subtract(b.pos).scale(0.35D));
            b.vel = next.subtract(b.pos);
            b.pos = next;
        } else {
            Vec3 next = b.pos.add(b.vel);
            BlockPos bp = BlockPos.containing(next);
            if (!lvl.getBlockState(bp).getCollisionShape(lvl, bp).isEmpty()) b.vel = Vec3.ZERO;
            else b.pos = next;
            b.vel = b.vel.scale(0.86D);
            // it waits while its owner draws Red
            Red r = reds.get(b.owner);
            if (r == null || r.fired) b.life--;
            if (b.life <= 0) {
                removeBlue(b, GONE);
                Abilities.cooldown(owner, Ability.PURPLE, 100);
                return;
            }
        }
        if (!b.ready && (b.age >= BLUE_CHARGE || b.credited >= READY_DAMAGE || b.kills >= READY_KILLS)) {
            b.ready = true;
            lvl.playSound(null, b.pos.x, b.pos.y, b.pos.z, Sfx.PULSE.get(), SoundSource.PLAYERS, 1.6F, Sfx.p(1.5F));
            lvl.playSound(null, b.pos.x, b.pos.y, b.pos.z, Sfx.GW_BLUE_READY.get(), SoundSource.PLAYERS, 5.0F, 1.0F);
            if (b.held) owner.sendSystemMessage(Component.literal("§9Blue§7 is ready: let go to leave it there"), true);
            if (!b.held) b.life = Math.max(b.life, BLUE_LIFE / 2);
        }
        if (b.age % 80 == 1) lvl.playSound(null, b.pos.x, b.pos.y, b.pos.z, Sfx.GW_BLUE_HOLD.get(), SoundSource.PLAYERS, 3.0F, 1.0F);
        pull(b, owner);
        if (b.age % 3 == 0 && b.eaten < EAT_CAP) eat(b, owner);
        if (b.age % 2 == 0) broadcast(b);
    }

    /** Everything near is dragged round and into the core; the core grinds what it holds. */
    private static void pull(Blue b, ServerPlayer caster) {
        for (LivingEntity e : Spell.around(caster, b.pos, PULL_RADIUS)) {
            Vec3 c = e.getBoundingBox().getCenter();
            Vec3 to = b.pos.subtract(c);
            double d = to.length();
            if (d > 1.0E-3D) {
                Vec3 n = to.scale(1.0D / d);
                Vec3 swirl = new Vec3(-n.z, 0.0D, n.x).scale(0.08D);
                Vec3 v = e.getDeltaMovement().scale(0.74D).add(n.scale(0.12D * Math.min(d, 4.0D))).add(swirl);
                e.setDeltaMovement(v);
                e.hurtMarked = true;
                e.fallDistance = 0.0F;
            }
            if (b.age % CORE_PERIOD == 0 && d <= CORE_RADIUS + e.getBbWidth() * 0.5D) {
                if (Spell.hurt(e, caster, CORE_DAMAGE)) {
                    b.credited += CORE_DAMAGE;
                    if (!e.isAlive()) b.kills++;
                }
            }
        }
    }

    /** The ground round Blue is torn up into it, a few blocks at a time. */
    private static void eat(Blue b, ServerPlayer owner) {
        ServerLevel lvl = b.level;
        List<Integer> ids = new ArrayList<>();
        List<Long> at = new ArrayList<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < 28 && ids.size() < 5; k++) {
            long s = b.age * 131L + k * 7L + b.entity * 31L;
            double u = hash(s) * 2.0D - 1.0D, phi = hash(s + 1L) * Math.PI * 2.0D, rr = EAT_RADIUS * Math.cbrt(hash(s + 2L));
            double q = Math.sqrt(1.0D - u * u);
            p.set(b.pos.x + q * Math.cos(phi) * rr, b.pos.y + u * rr, b.pos.z + q * Math.sin(phi) * rr);
            if (!lvl.isLoaded(p)) continue;
            // never the ground under its own caster
            double fx = p.getX() + 0.5D - owner.getX(), fz = p.getZ() + 0.5D - owner.getZ(), fy = p.getY() + 0.5D - owner.getY();
            if (fx * fx + fz * fz < 6.25D && fy < 1.0D && fy > -3.0D) continue;
            BlockState st = lvl.getBlockState(p);
            if (st.isAir() || !Spell.breakable(lvl, p, st)) continue;
            if (hasFluidNear(lvl, p)) continue;
            ids.add(Block.getId(st));
            at.add(p.asLong());
            Crater.setQuiet(lvl, p.immutable(), Blocks.AIR.defaultBlockState());
        }
        if (ids.isEmpty()) return;
        b.eaten += ids.size();
        int[] n = new int[ids.size()];
        long[] l = new long[at.size()];
        for (int i = 0; i < n.length; i++) { n[i] = ids.get(i); l[i] = at.get(i); }
        Abilities.fx(lvl, b.pos, 128.0D, new Packets.AbilityFx(Ability.PURPLE.ordinal(), FX_EAT, b.entity, b.pos.x, b.pos.y, b.pos.z, null, n, l));
        if (b.age % 6 == 0) lvl.playSound(null, b.pos.x, b.pos.y, b.pos.z, SoundEvents.DEEPSLATE_BREAK, SoundSource.BLOCKS, 0.8F, 0.6F);
    }

    private static boolean hasFluidNear(ServerLevel lvl, BlockPos p) {
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            if (!lvl.getFluidState(p.relative(d)).isEmpty()) return true;
        }
        return false;
    }

    private static void broadcast(Blue b) {
        int state = (b.held ? HELD : 0) | (b.ready ? READY : 0);
        Abilities.fx(b.level, b.pos, 160.0D, new Packets.AbilityFx(Ability.PURPLE, FX_BLUE, b.entity, b.pos, state, b.age));
    }

    private void removeBlue(Blue b, int why) {
        blues.remove(b.owner);
        b.level.playSound(null, b.pos.x, b.pos.y, b.pos.z, Sfx.GW_BLUE_VANISH.get(), SoundSource.PLAYERS, 5.0F, 1.0F);
        Abilities.fx(b.level, b.pos, 160.0D, new Packets.AbilityFx(Ability.PURPLE, FX_BLUE_END, b.entity, b.pos, why));
    }

    // ------------------------------------------------------------------ Red

    private void tickRed(Red r, ServerPlayer owner) {
        boolean here = owner != null && owner.isAlive() && owner.level() == r.level && !owner.isSpectator();
        if (!r.fired) {
            if (!here) {
                cancelRed(r);
                return;
            }
            if (r.shot && r.released && r.level.getGameTime() >= r.shotAt + SHOT_FORM) fireShot(r, owner);
            return;
        }
        if (!here) {
            reds.remove(r.owner);
            Abilities.fx(r.level, r.pos, 200.0D, new Packets.AbilityFx(Ability.PURPLE, FX_RED_END, r.entity, r.pos, 0.0F, r.power));
            return;
        }
        ServerLevel lvl = r.level;
        for (int s = 0; s < 3; s++) {
            Vec3 from = r.pos, to = r.pos.add(r.dir.scale(RED_SPEED / 3.0D));
            Blue b = blues.get(r.owner);
            if (b != null && !b.held && b.level == lvl && segmentDistance(b.pos, from, to) <= MEET) {
                meet(r, b, owner);
                return;
            }
            BlockHitResult hit = lvl.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
            Vec3 end = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : to;
            for (LivingEntity e : lvl.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(RED_HIT + 1.0D),
                    e -> Spell.target(e, owner))) {
                if (segmentDistance(e.getBoundingBox().getCenter(), from, end) <= RED_HIT + e.getBbWidth() * 0.5D) {
                    explodeRed(r, e.getBoundingBox().getCenter(), owner);
                    return;
                }
            }
            if (hit.getType() == HitResult.Type.BLOCK) {
                explodeRed(r, hit.getLocation(), owner);
                return;
            }
            r.pos = to;
            r.travelled += RED_SPEED / 3.0D;
            if (r.travelled >= RED_RANGE) {
                explodeRed(r, r.pos, owner);
                return;
            }
        }
        if (lvl.getGameTime() % 2 == 0) lvl.sendParticles(ParticleTypes.FLAME, r.pos.x, r.pos.y, r.pos.z, 1, 0.1D, 0.1D, 0.1D, 0.01D);
    }

    static double segmentDistance(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double l2 = ab.lengthSqr();
        double t = l2 < 1.0E-9D ? 0.0D : Mth.clamp(p.subtract(a).dot(ab) / l2, 0.0D, 1.0D);
        return p.distanceTo(a.add(ab.scale(t)));
    }

    private void explodeRed(Red r, Vec3 at, ServerPlayer caster) {
        reds.remove(r.owner);
        ServerLevel lvl = r.level;
        double rr = redCrater(r.power);
        lvl.playSound(null, at.x, at.y, at.z, Sfx.BOOM.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.9F));
        lvl.playSound(null, at.x, at.y, at.z, Sfx.FIREBALL.get(), SoundSource.PLAYERS, 2.0F, Sfx.p(0.5F));
        lvl.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 3, rr * 0.3D, rr * 0.3D, rr * 0.3D, 0.0D);
        Abilities.fx(lvl, at, 200.0D, new Packets.AbilityFx(Ability.PURPLE, FX_RED_END, r.entity, at, (float) rr, r.power));
        for (LivingEntity e : Spell.around(caster, at, rr + 2.0D)) {
            if (Spell.hurt(e, caster, RED_DAMAGE * r.power)) {
                Vec3 out = e.getBoundingBox().getCenter().subtract(at);
                out = out.lengthSqr() < 1.0E-4D ? r.dir : out.normalize();
                Vec3 v = out.add(r.dir.scale(1.4D)).add(0.0D, 0.5D, 0.0D);
                e.setDeltaMovement(v);
                e.hurtMarked = true;
            }
        }
        Carve.sphere(lvl, Mth.floor(at.x), Mth.floor(at.y), Mth.floor(at.z), (int) Math.round(rr), SCARRED);
        land(caster, at, rr);
    }

    private static final Carve.Lining SCARRED = (r, rr) -> {
        float f = r.nextFloat();
        return f < 0.5F ? null : (f < 0.75F ? Blocks.BLACKSTONE : f < 0.9F ? Blocks.MAGMA_BLOCK : Blocks.COARSE_DIRT).defaultBlockState();
    };

    /** The world's edge where purple has been: a violet stain over what's left. */
    private static final Carve.Lining STAINED = (r, rr) -> {
        float f = r.nextFloat();
        if (f < 0.35F) return null;
        return (f < 0.55F ? Blocks.CRYING_OBSIDIAN : f < 0.7F ? Blocks.OBSIDIAN : f < 0.85F ? Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.PURPLE) : Blocks.AMETHYST_BLOCK)
                .defaultBlockState();
    };

    // ------------------------------------------------------------------ Hollow Purple

    private void meet(Red r, Blue b, ServerPlayer caster) {
        reds.remove(r.owner);
        blues.remove(b.owner);
        ServerLevel lvl = r.level;
        Abilities.fx(lvl, b.pos, 200.0D, new Packets.AbilityFx(Ability.PURPLE, FX_BLUE_END, b.entity, b.pos, MERGED));
        Abilities.fx(lvl, r.pos, 200.0D, new Packets.AbilityFx(Ability.PURPLE, FX_RED_END, r.entity, r.pos, 0.0F, r.power));
        if (b.ready && r.full) {
            double cy = Math.min(b.pos.y + RISE, (lvl.getMaxY() + 1) - RADIUS * 0.5D);
            Vec3 center = new Vec3(b.pos.x, cy, b.pos.z);
            Hollow h = new Hollow(lvl, b.owner, caster.getId(), true, center, caster.position(), 1.0F, RADIUS);
            hollows.add(h);
            if (caster.isFallFlying()) caster.stopFallFlying();
            Abilities.cooldown(caster, Ability.PURPLE, 1200);
            lvl.playSound(null, center.x, center.y, center.z, Sfx.GW_PURPLE_FORMATION.get(), SoundSource.PLAYERS, 30.0F, 1.0F);
            lvl.playSound(null, center.x, center.y, center.z, Sfx.AWAKEN.get(), SoundSource.PLAYERS, 1.5F, Sfx.p(0.7F));
            Abilities.fx(lvl, center, 512.0D, new Packets.AbilityFx(Ability.PURPLE, FX_PURPLE, caster.getId(), center, RADIUS,
                    (float) b.pos.x, (float) b.pos.y, (float) b.pos.z, (float) r.pos.x, (float) r.pos.y, (float) r.pos.z));
        } else {
            float power = smallPower(b.credited, b.kills);
            int radius = smallRadius(power);
            Hollow h = new Hollow(lvl, b.owner, caster.getId(), false, b.pos, b.pos, power, radius);
            hollows.add(h);
            Abilities.cooldown(caster, Ability.PURPLE, 400);
            lvl.playSound(null, b.pos.x, b.pos.y, b.pos.z, Sfx.GW_PURPLE_SMALL.get(), SoundSource.PLAYERS, 12.0F, 1.0F);
            Abilities.fx(lvl, b.pos, 256.0D, new Packets.AbilityFx(Ability.PURPLE, FX_SMALL, caster.getId(), b.pos, radius, power,
                    (float) r.pos.x, (float) r.pos.y, (float) r.pos.z));
            caster.sendSystemMessage(Component.literal(!b.ready ? "§5Purple§7 (small: Blue wasn't ready)" : "§5Purple§7 (small: Red wasn't full)"), true);
        }
    }

    /** Returns true when it's over. */
    private boolean tickHollow(Hollow h, ServerPlayer caster) {
        boolean here = caster != null && caster.isAlive() && caster.level() == h.level && !caster.isSpectator();
        int detonate = h.full ? DETONATE : SMALL_BOOM;
        if (!here && h.age < detonate) {
            Abilities.fx(h.level, h.center, 512.0D, new Packets.AbilityFx(Ability.PURPLE, FX_CANCEL, h.entity, h.center));
            return true;
        }
        h.age++;
        ServerLevel lvl = h.level;
        Vec3 c = h.center;
        if (!h.full) {
            if ((h.age == 1 || h.age == 26) && h.age < SMALL_BOOM) lvl.playSound(null, c.x, c.y, c.z, Sfx.HUM.get(), SoundSource.PLAYERS, 2.0F, Sfx.p(1.5F));
            if (h.age == SMALL_BOOM) {
                lvl.playSound(null, c.x, c.y, c.z, Sfx.CRACK.get(), SoundSource.PLAYERS, 4.0F, Sfx.p(0.8F));
                lvl.playSound(null, c.x, c.y, c.z, Sfx.BOOM.get(), SoundSource.PLAYERS, 4.0F, Sfx.p(0.7F));
                double reach = h.radius * 1.5D;
                if (here) {
                    for (LivingEntity e : Spell.around(caster, c, reach)) {
                        if (Spell.hurt(e, caster, PURPLE_DAMAGE * h.power * 0.25F)) Spell.knock(e, c, 2.0D * h.power + 0.5D, 0.6D);
                    }
                }
                Carve.sphere(lvl, Mth.floor(c.x), Mth.floor(c.y), Mth.floor(c.z), h.radius, STAINED);
                land(caster, c, h.radius);
            }
            return h.age >= SMALL_END;
        }
        if (here && h.age < DETONATE + 12) root(caster, h);
        sounds(h);
        if (h.age < STRIKES && h.age % 3 == 1) strike(h, caster, h.age / 3);
        if (h.age > MERGE && h.age < DETONATE && h.age % 2 == 0 && h.lifted < LIFT_CAP) lift(h);
        if (h.age == DETONATE) detonate(h, here ? caster : null);
        if (h.age >= END) {
            if (caster != null) {
                safeLanding.put(h.owner, h.level.getGameTime() + 100L);
                caster.fallDistance = 0.0F;
            }
            return true;
        }
        return false;
    }

    private static void root(ServerPlayer p, Hollow h) {
        if (p.isFallFlying()) p.stopFallFlying();
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0.0F;
        if (p.position().distanceToSqr(h.anchor) > 1.0E-4D) p.connection.teleport(h.anchor.x, h.anchor.y, h.anchor.z, p.getYRot(), p.getXRot());
    }

    private static void sounds(Hollow h) {
        ServerLevel lvl = h.level;
        Vec3 c = h.center;
        int a = h.age;
        if (a == 90) lvl.playSound(null, c.x, c.y, c.z, Sfx.GW_PURPLE_MAX.get(), SoundSource.PLAYERS, 40.0F, 1.0F);
        if (a < MERGE && a % 70 == 1) lvl.playSound(null, c.x, c.y, c.z, Sfx.HUM.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.6F + a / 400.0F));
        if (a == SWIRL_END) lvl.playSound(null, c.x, c.y, c.z, Sfx.SURGE.get(), SoundSource.PLAYERS, 4.0F, Sfx.p(0.5F));
        if (a == MERGE) {
            lvl.playSound(null, c.x, c.y, c.z, Sfx.RIFT.get(), SoundSource.PLAYERS, 6.0F, Sfx.p(0.6F));
            lvl.playSound(null, c.x, c.y, c.z, Sfx.POWER_DOWN.get(), SoundSource.PLAYERS, 6.0F, Sfx.p(0.5F));
            for (ServerPlayer pl : lvl.players()) {
                if (pl.position().distanceToSqr(c) < 160.0D * 160.0D) {
                    pl.sendSystemMessage(Component.literal("§9Blue§7, §cRed§7... §5§lHollow Purple."), true);
                }
            }
        }
        if (a > VOID_END && a < DETONATE && a % 30 == 0) lvl.playSound(null, c.x, c.y, c.z, Sfx.PULSE.get(), SoundSource.PLAYERS, 5.0F, Sfx.p(0.5F));
        if (a == DETONATE - 20) lvl.playSound(null, c.x, c.y, c.z, Sfx.SONIC_CHARGE.get(), SoundSource.PLAYERS, 6.0F, Sfx.p(0.5F));
    }

    /** Violet lightning strikes the ground round where it's forming. */
    private static void strike(Hollow h, ServerPlayer caster, int i) {
        ServerLevel lvl = h.level;
        double[] o = offset(i * 11 + 5, h.radius * 0.6D);
        int x = Mth.floor(h.center.x + o[0]), z = Mth.floor(h.center.z + o[1]);
        if (!lvl.hasChunk(x >> 4, z >> 4)) return;
        int y = lvl.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        Vec3 at = new Vec3(x + 0.5D, y, z + 0.5D);
        lvl.playSound(null, at.x, at.y, at.z, Sfx.ZAP.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(1.4F));
        Abilities.fx(lvl, at, 512.0D, new Packets.AbilityFx(Ability.PURPLE, FX_STRIKE, h.entity, at));
        if (caster != null) {
            for (LivingEntity e : Spell.around(caster, at, 3.5D)) Spell.hurt(e, caster, 30.0F);
        }
        Carve.bowl(lvl, x, y - 1, z, 3, 3, 1.0D, 3, STAINED);
    }

    /** The ground round it comes loose and rises into its pull. */
    private static void lift(Hollow h) {
        ServerLevel lvl = h.level;
        List<Integer> ids = new ArrayList<>();
        List<Long> at = new ArrayList<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < 3 && h.lifted + ids.size() < LIFT_CAP; k++) {
            double[] o = offset(100 + h.age * 3 + k, h.radius * 0.7D);
            int x = Mth.floor(h.center.x + o[0]), z = Mth.floor(h.center.z + o[1]);
            if (!lvl.hasChunk(x >> 4, z >> 4)) continue;
            int y = lvl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            p.set(x, y, z);
            BlockState st = lvl.getBlockState(p);
            if (st.isAir() || !Spell.breakable(lvl, p, st) || hasFluidNear(lvl, p)) continue;
            ids.add(Block.getId(st));
            at.add(p.asLong());
            Crater.setQuiet(lvl, p.immutable(), Blocks.AIR.defaultBlockState());
        }
        h.lifted += Math.max(1, ids.size());
        if (ids.isEmpty()) return;
        int[] n = new int[ids.size()];
        long[] l = new long[at.size()];
        for (int i = 0; i < n.length; i++) { n[i] = ids.get(i); l[i] = at.get(i); }
        Vec3 c = h.center;
        Abilities.fx(lvl, c, 512.0D, new Packets.AbilityFx(Ability.PURPLE.ordinal(), FX_LIFT, h.entity, c.x, c.y, c.z, null, n, l));
    }

    private static void detonate(Hollow h, ServerPlayer caster) {
        ServerLevel lvl = h.level;
        Vec3 c = h.center;
        lvl.playSound(null, c.x, c.y, c.z, Sfx.BOOM_HUGE.get(), SoundSource.PLAYERS, 12.0F, Sfx.p(0.5F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.CRACK.get(), SoundSource.PLAYERS, 12.0F, Sfx.p(0.5F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.THUNDER.get(), SoundSource.PLAYERS, 10.0F, Sfx.p(0.6F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.RIFT.get(), SoundSource.PLAYERS, 10.0F, Sfx.p(0.4F));
        lvl.sendParticles(net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFFFF), c.x, c.y, c.z, 4, 3.0D, 3.0D, 3.0D, 0.0D);
        if (caster != null) {
            for (LivingEntity e : Spell.around(caster, c, h.radius * 1.5D)) {
                if (Spell.hurt(e, caster, PURPLE_DAMAGE)) Spell.knock(e, c, 2.5D, 0.8D);
            }
        }
        Carve.sphere(lvl, Mth.floor(c.x), Mth.floor(c.y), Mth.floor(c.z), h.radius, STAINED);
    }

    // ------------------------------------------------------------------ the shot

    private void fireShot(Red r, ServerPlayer p) {
        reds.remove(r.owner);
        Vec3 dir = p.getLookAngle().normalize();
        Vec3 pos = p.getEyePosition().add(dir.scale(SHOT_AHEAD));
        Shot s = new Shot(r.level, r.owner, p.getId(), pos, dir);
        shots.add(s);
        Abilities.cooldown(p, Ability.PURPLE, 600);
        land(p, pos, SHOT_CARVE);
        ServerLevel lvl = r.level;
        lvl.playSound(null, pos.x, pos.y, pos.z, Sfx.GW_PURPLE_FIRE.get(), SoundSource.PLAYERS, 12.0F, 1.0F);
        lvl.playSound(null, pos.x, pos.y, pos.z, Sfx.CRACK.get(), SoundSource.PLAYERS, 2.0F, Sfx.p(0.6F));
        lvl.playSound(null, pos.x, pos.y, pos.z, Sfx.POWER_DOWN.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.5F));
        Abilities.fx(lvl, pos, 256.0D, new Packets.AbilityFx(Ability.PURPLE, FX_SHOT_FIRE, p.getId(), pos,
                (float) dir.x, (float) dir.y, (float) dir.z));
    }

    /** Returns true when it's over. */
    private boolean tickShot(Shot s, ServerPlayer caster) {
        ServerLevel lvl = s.level;
        Vec3 from = s.pos, to = s.pos.add(s.dir.scale(SHOT_SPEED));
        if (caster != null && caster.level() == lvl) {
            for (LivingEntity e : lvl.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(SHOT_RADIUS + 2.0D),
                    e -> Spell.target(e, caster))) {
                if (segmentDistance(e.getBoundingBox().getCenter(), from, to) > SHOT_RADIUS + 1.0D + e.getBbWidth() * 0.5D) continue;
                if (s.struck.add(e.getUUID()) && Spell.hurt(e, caster, PURPLE_DAMAGE)) Spell.knock(e, to, 1.2D, 0.4D);
            }
        }
        s.pos = to;
        s.travelled += SHOT_SPEED;
        if (s.travelled - s.carved >= 2.0D) {
            s.carved = s.travelled;
            Carve.sphere(lvl, Mth.floor(to.x), Mth.floor(to.y), Mth.floor(to.z), SHOT_CARVE, null);
        }
        if ((int) s.travelled % 40 == 0) lvl.playSound(null, to.x, to.y, to.z, Sfx.HUM.get(), SoundSource.PLAYERS, 2.0F, Sfx.p(0.5F));
        if (s.travelled >= SHOT_RANGE) {
            lvl.playSound(null, to.x, to.y, to.z, Sfx.BOOM.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.6F));
            Abilities.fx(lvl, to, 256.0D, new Packets.AbilityFx(Ability.PURPLE, FX_SHOT_END, s.entity, to));
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ cleanup

    @Override
    public void forget(UUID id) {
        Blue b = blues.get(id);
        if (b != null) removeBlue(b, GONE);
        Red r = reds.remove(id);
        if (r != null) {
            Vec3 at = r.pos != null ? r.pos : r.start;
            Abilities.fx(r.level, at, 200.0D, new Packets.AbilityFx(Ability.PURPLE, FX_CANCEL, r.entity, at));
        }
        safeLanding.remove(id);
    }

    @Override
    public void reset() {
        blues.clear();
        reds.clear();
        hollows.clear();
        shots.clear();
        safeLanding.clear();
    }
}
