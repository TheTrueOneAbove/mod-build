package com.trueoneabove.ability;

import com.trueoneabove.Sfx;
import com.trueoneabove.Crater;
import com.trueoneabove.Packets;
import com.trueoneabove.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Block Dominion (ported from God Wand, cut down to its heart): hold Alt and the ground round you tears loose, block by
 * block, and circles you; let go and they fire one after another at whatever you look at, bursting where they strike.
 * God Wand's wings, pillar, cages, meteor dive and earthen surge are not part of this port.
 */
public final class BlockDominion extends Power {
    public static final int FX_GRAB = 0, FX_FIRE = 1, FX_HIT = 2, FX_DROP = 3;
    public static final int CAPACITY = Platform.ANDROID ? 32 : 48;
    public static final double SPEED = 3.2D, RANGE = 120.0D, REACH = 7.0D;
    private static final float DAMAGE = 45.0F;
    private static final double BLAST = 2.5D;
    private static final int CRATER = 2, COOLDOWN = 80;

    /** Where the i-th block circles, t ticks after the cast began, round a player standing at (x, y, z). */
    public static Vec3 orbit(double x, double y, double z, int i, float t) {
        int ring = i % 3;
        double a = i * 2.399963229728653D + t * (0.045D + 0.02D * ring) * (ring == 1 ? -1.0D : 1.0D);
        double r = 2.4D + ring * 1.3D;
        double h = 1.1D + ring * 0.7D + Math.sin(t * 0.07D + i) * 0.25D;
        return new Vec3(x + Math.cos(a) * r, y + h, z + Math.sin(a) * r);
    }

    private static final class Shot {
        final int index;
        final BlockState state;
        Vec3 pos;
        final Vec3 dir;
        double travelled;

        Shot(int index, BlockState state, Vec3 pos, Vec3 dir) { this.index = index; this.state = state; this.pos = pos; this.dir = dir; }
    }

    private static final class Task {
        final ServerLevel level;
        final UUID owner;
        final int entity;
        final long start;
        /** What's circling: the slot index of each, and its block. */
        final List<Integer> slots = new ArrayList<>();
        final List<BlockState> states = new ArrayList<>();
        final List<Shot> shots = new ArrayList<>();
        int grabbed, tries;
        boolean firing;
        long nextShot;
        Vec3 at;

        Task(ServerLevel level, UUID owner, int entity, long start, Vec3 at) {
            this.level = level; this.owner = owner; this.entity = entity; this.start = start; this.at = at;
        }
    }

    private final Map<UUID, Task> tasks = new HashMap<>();

    @Override
    public void press(ServerPlayer p) {
        if (tasks.containsKey(p.getUUID())) return;
        if (!Abilities.ready(p, Ability.BLOCK_DOMINION)) return;
        ServerLevel lvl = p.serverLevel();
        tasks.put(p.getUUID(), new Task(lvl, p.getUUID(), p.getId(), lvl.getGameTime(), p.position()));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.DEEPSLATE_BREAK, SoundSource.PLAYERS, 1.2F, 0.6F);
    }

    @Override
    public void hold(ServerPlayer p, int held) {
        Task t = tasks.get(p.getUUID());
        if (t == null || t.firing || held % 2 != 0 || t.grabbed >= CAPACITY) return;
        grab(t, p, held < 20 ? 1 : 2);
    }

    @Override
    public void release(ServerPlayer p, int held) {
        Task t = tasks.get(p.getUUID());
        if (t == null || t.firing) return;
        if (t.slots.isEmpty()) {
            tasks.remove(p.getUUID());
            if (p.isAlive()) p.displayClientMessage(Component.literal("§7Block Dominion: nothing loose to take"), true);
            return;
        }
        if (!p.isAlive()) {
            drop(t);
            tasks.remove(p.getUUID());
            return;
        }
        t.firing = true;
        t.nextShot = t.level.getGameTime();
        Abilities.cooldown(p, Ability.BLOCK_DOMINION, COOLDOWN);
    }

    /** Tear up to n blocks off the ground round the player and set them circling. */
    private static void grab(Task t, ServerPlayer p, int n) {
        ServerLevel lvl = t.level;
        List<Integer> ids = new ArrayList<>(), slots = new ArrayList<>();
        List<Long> at = new ArrayList<>();
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int k = 0; k < 10 && ids.size() < n && t.grabbed + ids.size() < CAPACITY; k++) {
            long s = t.tries++ * 7919L + t.entity * 104729L;
            double a = Purple.hash(s) * Math.PI * 2.0D, d = 2.0D + (REACH - 2.0D) * Math.sqrt(Purple.hash(s + 1L));
            int x = Mth.floor(p.getX() + Math.cos(a) * d), z = Mth.floor(p.getZ() + Math.sin(a) * d);
            if (!lvl.hasChunk(x >> 4, z >> 4)) continue;
            int y = lvl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            if (Math.abs(y - p.getY()) > 6.0D) continue;
            q.set(x, y, z);
            BlockState st = lvl.getBlockState(q);
            if (st.isAir() || !Spell.breakable(lvl, q, st) || st.canBeReplaced() || wet(lvl, q)) continue;
            int slot = t.grabbed + ids.size();
            ids.add(Block.getId(st));
            at.add(q.asLong());
            slots.add(slot);
            t.slots.add(slot);
            t.states.add(st);
            Crater.setQuiet(lvl, q.immutable(), Blocks.AIR.defaultBlockState());
        }
        if (ids.isEmpty()) return;
        t.grabbed += ids.size();
        int[] nn = new int[ids.size() * 2];
        long[] l = new long[at.size()];
        for (int i = 0; i < ids.size(); i++) { nn[i * 2] = slots.get(i); nn[i * 2 + 1] = ids.get(i); l[i] = at.get(i); }
        Abilities.fx(lvl, p.position(), 128.0D, new Packets.AbilityFx(Ability.BLOCK_DOMINION.ordinal(), FX_GRAB, t.entity,
                p.getX(), p.getY(), p.getZ(), new float[]{lvl.getGameTime() - t.start}, nn, l));
        if (t.grabbed % 4 == 1) lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.GW_DOMINION_PICKUP.get(), SoundSource.PLAYERS, 3.0F, 0.9F + 0.2F * (float) Purple.hash(t.grabbed));
        if ((lvl.getGameTime() - t.start) % 80 < 2) lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.GW_DOMINION_ORBIT_LOOP.get(), SoundSource.PLAYERS, 3.0F, 1.0F);
        if (t.grabbed >= CAPACITY) p.displayClientMessage(Component.literal("§6Block Dominion§7: full. Let go to fire"), true);
    }

    private static boolean wet(ServerLevel lvl, BlockPos p) {
        for (Direction d : Direction.values()) if (!lvl.getFluidState(p.relative(d)).isEmpty()) return true;
        return false;
    }

    /** What the player is looking at: a mob near the line of sight, else the block, else as far as it goes. */
    private static Vec3 target(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        Vec3 far = eye.add(look.scale(RANGE));
        BlockHitResult hit = p.level().clip(new ClipContext(eye, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 end = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : far;
        double reach = end.distanceTo(eye);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(3.0D), e -> Spell.target(e, p))) {
            Vec3 c = e.getBoundingBox().getCenter();
            double along = c.subtract(eye).dot(look);
            if (along < 1.0D || along > reach + 2.0D) continue;
            double off = Purple.segmentDistance(c, eye, end);
            if (off > 2.5D + e.getBbWidth() * 0.5D) continue;
            double score = off * 4.0D + along * 0.05D;
            if (score < bestScore) { bestScore = score; best = e; }
        }
        return best != null ? best.getBoundingBox().getCenter() : end;
    }

    @Override
    public void tick(MinecraftServer server) {
        if (tasks.isEmpty()) return;
        Iterator<Map.Entry<UUID, Task>> it = tasks.entrySet().iterator();
        while (it.hasNext()) {
            Task t = it.next().getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(t.owner);
            boolean here = p != null && p.isAlive() && p.level() == t.level && !p.isSpectator();
            if (!here) {
                drop(t);
                it.remove();
                continue;
            }
            ServerLevel lvl = t.level;
            long now = lvl.getGameTime();
            t.at = p.position();
            if (t.firing && !t.slots.isEmpty() && now >= t.nextShot) {
                t.nextShot = now + 2L;
                Vec3 aim = target(p);
                for (int k = 0; k < 2 && !t.slots.isEmpty(); k++) fire(t, p, aim, now);
            }
            Iterator<Shot> si = t.shots.iterator();
            while (si.hasNext()) if (fly(t, si.next(), p)) si.remove();
            if (t.firing && t.slots.isEmpty() && t.shots.isEmpty()) it.remove();
        }
    }

    private static void fire(Task t, ServerPlayer p, Vec3 aim, long now) {
        int last = t.slots.size() - 1;
        int slot = t.slots.remove(last);
        BlockState st = t.states.remove(last);
        Vec3 from = orbit(p.getX(), p.getY(), p.getZ(), slot, now - t.start);
        Vec3 dir = aim.subtract(from);
        dir = dir.lengthSqr() < 1.0E-4D ? p.getLookAngle() : dir.normalize();
        t.shots.add(new Shot(slot, st, from, dir));
        ServerLevel lvl = t.level;
        if (slot % 3 == 0) lvl.playSound(null, from.x, from.y, from.z, Sfx.GW_DOMINION_FIRE.get(), SoundSource.PLAYERS, 4.0F, 0.9F + 0.2F * (float) Purple.hash(slot * 31L));
        if (slot % 12 == 0) lvl.playSound(null, from.x, from.y, from.z, Sfx.GW_DOMINION_VOLLEY_RELEASE.get(), SoundSource.PLAYERS, 6.0F, 1.0F);
        Abilities.fx(lvl, from, 160.0D, new Packets.AbilityFx(Ability.BLOCK_DOMINION.ordinal(), FX_FIRE, t.entity, from.x, from.y, from.z,
                new float[]{(float) dir.x, (float) dir.y, (float) dir.z}, new int[]{slot, Block.getId(st)}, null));
    }

    /** Returns true when the shot is spent. */
    private static boolean fly(Task t, Shot s, ServerPlayer p) {
        ServerLevel lvl = t.level;
        for (int k = 0; k < 2; k++) {
            Vec3 from = s.pos, to = s.pos.add(s.dir.scale(SPEED * 0.5D));
            BlockHitResult hit = lvl.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            Vec3 end = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : to;
            for (LivingEntity e : lvl.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(1.5D), e -> Spell.target(e, p))) {
                if (Purple.segmentDistance(e.getBoundingBox().getCenter(), from, end) <= 0.8D + e.getBbWidth() * 0.5D) {
                    burst(t, s, e.getBoundingBox().getCenter(), p);
                    return true;
                }
            }
            if (hit.getType() == HitResult.Type.BLOCK) {
                burst(t, s, hit.getLocation(), p);
                return true;
            }
            s.pos = to;
            s.travelled += SPEED * 0.5D;
            if (s.travelled >= RANGE) {
                burst(t, s, s.pos, p);
                return true;
            }
        }
        return false;
    }

    private static void burst(Task t, Shot s, Vec3 at, ServerPlayer p) {
        ServerLevel lvl = t.level;
        if (s.index % 2 == 0) lvl.playSound(null, at.x, at.y, at.z, Sfx.GW_DOMINION_IMPACT.get(), SoundSource.PLAYERS, 5.0F, 0.9F + 0.2F * (float) Purple.hash(s.index));
        lvl.playSound(null, at.x, at.y, at.z, s.state.getSoundType().getBreakSound(), SoundSource.BLOCKS, 1.5F, 0.8F);
        lvl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s.state), at.x, at.y, at.z, 24, 0.6D, 0.6D, 0.6D, 0.2D);
        Abilities.fx(lvl, at, 160.0D, new Packets.AbilityFx(Ability.BLOCK_DOMINION.ordinal(), FX_HIT, t.entity, at.x, at.y, at.z,
                null, new int[]{s.index}, null));
        for (LivingEntity e : Spell.around(p, at, BLAST)) {
            if (Spell.hurt(e, p, DAMAGE)) Spell.knock(e, at, 0.6D, 0.25D);
        }
        Carve.sphere(lvl, Mth.floor(at.x), Mth.floor(at.y), Mth.floor(at.z), CRATER, null);
    }

    /** The caster is gone: whatever is still circling falls. */
    private static void drop(Task t) {
        if (t.slots.isEmpty() && t.shots.isEmpty()) return;
        Abilities.fx(t.level, t.at, 160.0D, new Packets.AbilityFx(Ability.BLOCK_DOMINION, FX_DROP, t.entity, t.at));
    }

    @Override
    public void forget(UUID id) {
        Task t = tasks.remove(id);
        if (t != null) drop(t);
    }

    @Override
    public void reset() {
        tasks.clear();
    }
}
