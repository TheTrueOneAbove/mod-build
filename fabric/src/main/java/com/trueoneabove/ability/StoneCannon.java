package com.trueoneabove.ability;

import com.trueoneabove.Sfx;
import com.trueoneabove.Packets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
 * Stone Cannon (ported from God Wand): hold Alt and a boulder packs itself together in front of you, four stages
 * over four seconds; let go and it leaves at up to 5.4 blocks a tick, bores through the ground where it lands and
 * flattens everything round the hole.
 */
public final class StoneCannon extends Power {
    public static final int FX_CHARGE = 0, FX_LEVEL = 1, FX_FIRE = 2, FX_IMPACT = 3, FX_CANCEL = 4;

    public static int level(int ticks) { return ticks >= 80 ? 4 : ticks >= 50 ? 3 : ticks >= 25 ? 2 : 1; }

    private static final float[] DAMAGE = {65.0F, 120.0F, 185.0F, 260.0F};
    private static final double[] BLAST = {3.0D, 4.5D, 6.0D, 8.0D};
    public static final double[] SPEED = {2.8D, 3.6D, 4.5D, 5.4D};
    private static final double[] RECOIL = {0.4D, 0.75D, 1.15D, 1.65D};
    /** The boulder's radius at each stage (its hit box, and how the client draws it). */
    public static final double[] SIZE = {0.55D, 0.75D, 0.95D, 1.2D};
    private static final int LIFE = 90;

    private final Set<UUID> charging = new HashSet<>();

    private static final class Shot {
        final ServerLevel level;
        final UUID owner;
        final int id, lvl;
        Vec3 pos, vel;
        int age;

        Shot(ServerLevel level, UUID owner, int id, int lvl, Vec3 pos, Vec3 vel) {
            this.level = level; this.owner = owner; this.id = id; this.lvl = lvl; this.pos = pos; this.vel = vel;
        }
    }

    private final List<Shot> shots = new ArrayList<>();
    private int nextId = 1;

    /** Where the boulder hangs while it forms. */
    public static Vec3 holdPoint(ServerPlayer p) {
        return p.getEyePosition().add(p.getViewVector(1.0F).scale(2.0D)).add(0.0D, -0.22D, 0.0D);
    }

    @Override
    public void press(ServerPlayer p) {
        if (!Abilities.ready(p, Ability.STONE_CANNON)) return;
        charging.add(p.getUUID());
        ServerLevel lvl = p.level();
        BlockPos at = p.blockPosition();
        lvl.playSound(null, at, SoundEvents.DEEPSLATE_BREAK, SoundSource.PLAYERS, 1.0F, 0.65F);
        lvl.playSound(null, at, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.55F, 1.6F);
        Abilities.fx(lvl, p.position(), 96.0D, new Packets.AbilityFx(Ability.STONE_CANNON, FX_CHARGE, p.getId(), holdPoint(p)));
    }

    @Override
    public void hold(ServerPlayer p, int t) {
        if (!charging.contains(p.getUUID())) return;
        ServerLevel lvl = p.level();
        BlockPos at = p.blockPosition();
        if (t == 3) {
            lvl.playSound(null, at, SoundEvents.BASALT_PLACE, SoundSource.PLAYERS, 0.95F, 1.25F);
            lvl.playSound(null, at, SoundEvents.DEEPSLATE_PLACE, SoundSource.PLAYERS, 0.9F, 1.15F);
        } else if (t == 6) {
            lvl.playSound(null, at, SoundEvents.STONE_PLACE, SoundSource.PLAYERS, 0.95F, 1.35F);
            lvl.playSound(null, at, SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.45F, 1.7F);
        } else if (t == 10) {
            lvl.playSound(null, at, SoundEvents.BASALT_BREAK, SoundSource.PLAYERS, 0.85F, 1.4F);
        }
        if (t % 12 == 0) {
            float k = Math.min(1.0F, t / 80.0F);
            lvl.playSound(null, at, SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.28F + 0.14F * k, 0.65F + Math.min(t, 80) * 0.008F);
        }
        if (t < 50 && t % 2 == 0) lvl.playSound(null, at, SoundEvents.BASALT_HIT, SoundSource.PLAYERS, 0.28F, 0.8F + t * 0.006F);
        int stage = level(t);
        Vec3 hp = holdPoint(p);
        // stone torn up from the ground round you, flying into the boulder
        if (t % 2 == 0) {
            for (int i = 0; i < 3; i++) {
                double r = 3.5D + lvl.getRandom().nextDouble() * 5.0D, a = lvl.getRandom().nextDouble() * Math.PI * 2.0D;
                double x = p.getX() + Math.cos(a) * r, z = p.getZ() + Math.sin(a) * r, y = p.getY() + 0.1D;
                BlockState below = lvl.getBlockState(BlockPos.containing(x, y, z).below());
                BlockState st = below.isAir() ? Blocks.STONE.defaultBlockState() : below;
                Vec3 v = hp.subtract(x, y, z).normalize().scale(0.45D + stage * 0.12D);
                lvl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, st), x, y, z, 0, v.x, v.y, v.z, 1.0D);
            }
        }
        if (stage >= 3 && t % 2 == 0) lvl.sendParticles(ParticleTypes.ELECTRIC_SPARK, hp.x, hp.y, hp.z, 3, 0.15D, 0.15D, 0.15D, 0.05D);
        if (t == 25 || t == 50 || t == 80) {
            lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.SURGE.get(), SoundSource.PLAYERS, 0.65F, Sfx.p(0.85F + stage * 0.15F));
            Abilities.fx(lvl, p.position(), 96.0D, new Packets.AbilityFx(Ability.STONE_CANNON, FX_LEVEL, p.getId(), hp, stage));
        }
    }

    @Override
    public void release(ServerPlayer p, int t) {
        if (!charging.remove(p.getUUID())) return;
        if (!p.isAlive()) {
            Abilities.fx(p.level(), p.position(), 96.0D, new Packets.AbilityFx(Ability.STONE_CANNON, FX_CANCEL, p.getId(), p.position()));
            return;
        }
        fire(p, level(t));
    }

    private void fire(ServerPlayer p, int stage) {
        ServerLevel lvl = p.level();
        Vec3 look = p.getViewVector(1.0F);
        Vec3 from = p.getEyePosition().add(look.scale(1.5D));
        Vec3 vel = look.scale(SPEED[stage - 1]);
        Shot s = new Shot(lvl, p.getUUID(), nextId++, stage, from, vel);
        shots.add(s);
        Abilities.cooldown(p, Ability.STONE_CANNON, 10 + stage * 5);
        double rec = RECOIL[stage - 1];
        p.push(-look.x * rec, -look.y * rec * 0.4D + 0.12D, -look.z * rec);
        p.hurtMarked = true;
        lvl.sendParticles(ParticleTypes.SONIC_BOOM, from.x, from.y, from.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        lvl.sendParticles(net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFFFF), from.x, from.y, from.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        lvl.sendParticles(ParticleTypes.SWEEP_ATTACK, from.x, from.y, from.z, 3, 0.2D, 0.2D, 0.2D, 0.05D);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.CRACK.get(), SoundSource.PLAYERS, 1.15F, Sfx.p(1.4F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.SLAM.get(), SoundSource.PLAYERS, 0.85F, Sfx.p(0.5F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.BOOM.get(), SoundSource.PLAYERS, 0.65F, Sfx.p(1.4F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.GW_DOMINION_FIRE.get(), SoundSource.PLAYERS, 0.9F, 1.0F);
        Abilities.fx(lvl, from, 256.0D, new Packets.AbilityFx(Ability.STONE_CANNON.ordinal(), FX_FIRE, p.getId(), from.x, from.y, from.z,
                new float[]{(float) vel.x, (float) vel.y, (float) vel.z, stage}, new int[]{s.id}, null));
    }

    @Override
    public void tick(MinecraftServer server) {
        if (shots.isEmpty()) return;
        Iterator<Shot> it = shots.iterator();
        while (it.hasNext()) {
            Shot s = it.next();
            ServerPlayer owner = server.getPlayerList().getPlayer(s.owner);
            if (owner == null || owner.level() != s.level || ++s.age > LIFE || !s.level.isLoaded(BlockPos.containing(s.pos))) {
                Abilities.fx(s.level, s.pos, 256.0D, new Packets.AbilityFx(Ability.STONE_CANNON.ordinal(), FX_IMPACT, -1,
                        s.pos.x, s.pos.y, s.pos.z, new float[]{0, 0, 0, s.lvl, 0}, new int[]{s.id}, null));
                it.remove();
                continue;
            }
            Vec3 to = s.pos.add(s.vel);
            double size = SIZE[s.lvl - 1];
            // the first living thing along the way, or the ground
            LivingEntity hitE = null;
            double best = Double.MAX_VALUE;
            AABB sweep = new AABB(s.pos, to).inflate(size + 1.0D);
            for (LivingEntity e : s.level.getEntitiesOfClass(LivingEntity.class, sweep, e -> Spell.target(e, owner))) {
                Vec3 c = e.getBoundingBox().getCenter();
                double t = segmentT(s.pos, to, c);
                Vec3 on = s.pos.add(to.subtract(s.pos).scale(t));
                double reach = size + Math.max(e.getBbWidth(), e.getBbHeight()) * 0.5D;
                if (on.distanceToSqr(c) <= reach * reach && t < best) { best = t; hitE = e; }
            }
            BlockHitResult bh = s.level.clip(new ClipContext(s.pos, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
            double bt = bh.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : s.pos.distanceTo(bh.getLocation()) / Math.max(1.0E-6D, s.vel.length());
            if (hitE != null && best <= bt) {
                Vec3 at = s.pos.add(to.subtract(s.pos).scale(best));
                Spell.hurt(hitE, owner, DAMAGE[s.lvl - 1]);
                impact(s, owner, at, s.vel.normalize().reverse(), hitE);
                it.remove();
            } else if (bh.getType() != HitResult.Type.MISS) {
                Vec3 n = Vec3.atLowerCornerOf(bh.getDirection().getUnitVec3i());
                impact(s, owner, bh.getLocation(), n, null);
                it.remove();
            } else {
                s.pos = to;
            }
        }
    }

    private static double segmentT(Vec3 a, Vec3 b, Vec3 c) {
        Vec3 ab = b.subtract(a);
        double l2 = ab.lengthSqr();
        return l2 < 1.0E-9D ? 0.0D : Mth.clamp(c.subtract(a).dot(ab) / l2, 0.0D, 1.0D);
    }

    private void impact(Shot s, ServerPlayer owner, Vec3 at, Vec3 normal, LivingEntity direct) {
        ServerLevel lvl = s.level;
        int stage = s.lvl;
        double blast = BLAST[stage - 1] * 1.25D;
        for (LivingEntity e : Spell.around(owner, at, blast)) {
            if (e == direct) continue;
            double d = e.getBoundingBox().getCenter().distanceTo(at);
            float dmg = (float) Math.max(30.0D, DAMAGE[stage - 1] * 0.75D * (1.0D - d / (blast + 1.0D)));
            if (Spell.hurt(e, owner, dmg)) Spell.knock(e, at, 1.8D, 0.65D);
        }
        if (direct != null && direct.isAlive()) Spell.knock(direct, at, 1.8D, 0.65D);
        // bore through: a tunnel along the line of flight, from the surface in
        Vec3 dir = s.vel.normalize();
        double r = 0.9D + 0.45D * stage, len = r * 3.2D;
        Vec3 start = at.subtract(dir.scale(r * 0.6D)), end = at.add(dir.scale(len));
        List<Long> sample = new ArrayList<>();
        List<Integer> states = new ArrayList<>();
        int broken = 0;
        AABB box = new AABB(start, end).inflate(r + 0.5D);
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
            for (int y = Mth.floor(box.minY); y <= Mth.floor(box.maxY); y++) {
                for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
                    Vec3 c = new Vec3(x + 0.5D, y + 0.5D, z + 0.5D);
                    double t = segmentT(start, end, c);
                    // narrowing toward the far end, like a drill bit
                    double rr = r * (1.0D - 0.55D * t);
                    if (c.distanceToSqr(start.add(end.subtract(start).scale(t))) > rr * rr) continue;
                    mp.set(x, y, z);
                    if (!lvl.isLoaded(mp)) continue;
                    BlockState st = lvl.getBlockState(mp);
                    if (!Spell.breakable(lvl, mp, st)) continue;
                    lvl.setBlock(mp, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    broken++;
                    if (sample.size() < 40 && (broken < 12 || lvl.getRandom().nextInt(3) == 0)) {
                        sample.add(mp.asLong());
                        states.add(Block.getId(st));
                    }
                }
            }
        }
        lvl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, stage >= 3 ? 2 : 1, 1.0D, 1.0D, 1.0D, 0.0D);
        lvl.sendParticles(ParticleTypes.SONIC_BOOM, at.x, at.y, at.z, 2, 0.2D, 0.2D, 0.2D, 0.0D);
        lvl.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 8, 1.2D, 0.8D, 1.2D, 0.1D);
        lvl.playSound(null, at.x, at.y, at.z, Sfx.BOOM.get(), SoundSource.PLAYERS, 1.4F, Sfx.p(0.6F));
        lvl.playSound(null, at.x, at.y, at.z, Sfx.CRACK.get(), SoundSource.PLAYERS, 0.7F, Sfx.p(1.2F));
        lvl.playSound(null, at.x, at.y, at.z, Sfx.SLAM.get(), SoundSource.PLAYERS, 0.85F, Sfx.p(0.5F));
        lvl.playSound(null, at.x, at.y, at.z, Sfx.GW_DOMINION_IMPACT.get(), SoundSource.PLAYERS, 1.4F, 1.0F);
        long[] l = new long[sample.size()];
        int[] n = new int[sample.size() + 1];
        n[0] = s.id;
        for (int i = 0; i < l.length; i++) { l[i] = sample.get(i); n[i + 1] = states.get(i); }
        Abilities.fx(lvl, at, 256.0D, new Packets.AbilityFx(Ability.STONE_CANNON.ordinal(), FX_IMPACT, -1, at.x, at.y, at.z,
                new float[]{(float) normal.x, (float) normal.y, (float) normal.z, stage, 1}, n, l));
    }

    @Override
    public void forget(UUID id) {
        charging.remove(id);
        shots.removeIf(s -> s.owner.equals(id));
    }

    @Override
    public void reset() {
        charging.clear();
        shots.clear();
    }
}
