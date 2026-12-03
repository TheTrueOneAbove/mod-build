package com.trueoneabove.ability;

import com.trueoneabove.Crater;
import com.trueoneabove.Packets;
import com.trueoneabove.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Earth Drill (ported from God Wand): hold Alt to charge (four stages), let go. The ground round the spot you look
 * at tears loose and climbs into the sky, packs into a boulder, twists into a red-hot spiral drill and drives
 * straight down, leaving a deep pit with spiral grooves.
 */
public final class EarthDrill extends Power {
    public static final int FX_CHARGE = 0, FX_LEVEL = 1, FX_LAUNCH = 2, FX_IMPACT = 3, FX_CANCEL = 4;
    public static final int ASSEMBLY_END = 88, SPIN_END = 158, IMPACT = 167, END = 176;

    public static int level(int ticks) { return ticks >= 68 ? 4 : ticks >= 44 ? 3 : ticks >= 22 ? 2 : 1; }

    public static final double[] RANGE = {28.0D, 45.0D, 65.0D, 85.0D};
    public static final double[] RADIUS = {9.0D, 13.5D, 19.0D, 24.0D};
    public static final double[] BOULDER = {2.5D, 3.6D, 5.0D, 6.5D};
    private static final int[] MAX_BLOCKS = Platform.ANDROID ? new int[]{110, 140, 190, 240} : new int[]{159, 200, 300, 420};
    private static final int[] PIT_R = {8, 13, 18, 23};
    private static final int[] PIT_D = {19, 28, 41, 54};
    private static final float[] MULT = {1.2F, 1.8F, 2.8F, 3.8F};
    private static final int CARVE_PER_TICK = Platform.ANDROID ? 1500 : 4000;
    private static final Vector3f RED = new Vector3f(1.0F, 0.05F, 0.12F);

    /** How high above the target the boulder gathers. */
    public static double hover(double boulder) { return 18.0D + 2.2D * boulder + 2.0D * Math.max(0.0D, boulder - 5.0D); }

    /** The pit's depth below the surface at (dx, dz) from its middle: a cone with three spiral grooves. */
    public static int pitDepth(int dx, int dz, int r, int d) {
        double h = Math.hypot(dx, dz);
        double cone = Math.pow(Math.max(0.0D, 1.0D - h / r), 1.55D) * d;
        if (cone <= 0.0D) return 0;
        return (int) Math.round(cone + Math.sin(Math.atan2(dz, dx) * 3.0D + h * 0.85D) * 1.5D);
    }

    private final Set<UUID> charging = new HashSet<>();

    private static final class Task {
        final ServerLevel level;
        final UUID owner;
        final int lvl;
        final BlockPos target;
        final Vec3 core;
        int age;
        /** The pit's columns, nearest the middle first: x, z, top y, depth. */
        int[] cols;
        int col, colY = Integer.MIN_VALUE;

        Task(ServerLevel level, UUID owner, int lvl, BlockPos target, Vec3 core) {
            this.level = level; this.owner = owner; this.lvl = lvl; this.target = target; this.core = core;
        }
    }

    private final List<Task> tasks = new ArrayList<>();

    /** The block the caster is aiming at for a cast at this stage (null: nothing in reach). */
    public static BlockPos aim(ServerPlayer p, int stage) {
        Vec3 eye = p.getEyePosition();
        Vec3 to = eye.add(p.getViewVector(1.0F).scale(RANGE[stage - 1]));
        BlockHitResult bh = p.level().clip(new ClipContext(eye, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, p));
        if (bh.getType() != HitResult.Type.BLOCK) return null;
        BlockPos b = bh.getBlockPos();
        return p.level().getBlockState(b).isAir() ? b.below() : b;
    }

    @Override
    public void press(ServerPlayer p) {
        if (!Abilities.ready(p, Ability.EARTH_DRILL)) return;
        charging.add(p.getUUID());
        ServerLevel lvl = p.serverLevel();
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.DEEPSLATE_BREAK, SoundSource.PLAYERS, 0.9F, 0.55F);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BLAZE_AMBIENT, SoundSource.PLAYERS, 0.5F, 0.5F);
        Abilities.fx(lvl, p.position(), 96.0D, new Packets.AbilityFx(Ability.EARTH_DRILL, FX_CHARGE, p.getId(), p.position()));
    }

    @Override
    public void hold(ServerPlayer p, int t) {
        if (!charging.contains(p.getUUID())) return;
        ServerLevel lvl = p.serverLevel();
        if (t % 3 == 0) {
            lvl.sendParticles(new DustParticleOptions(RED, 1.3F), p.getX(), p.getY() + 1.0D, p.getZ(), 3, 0.6D, 0.8D, 0.6D, 0.02D);
        }
        if (t % 8 == 0) lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.3F, 0.5F + t * 0.006F);
        if (t == 22 || t == 44 || t == 68) {
            int stage = level(t);
            lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 0.65F, 0.7F + stage * 0.15F);
            Abilities.fx(lvl, p.position(), 96.0D, new Packets.AbilityFx(Ability.EARTH_DRILL, FX_LEVEL, p.getId(), p.position(), stage));
        }
    }

    @Override
    public void release(ServerPlayer p, int t) {
        if (!charging.remove(p.getUUID())) return;
        ServerLevel lvl = p.serverLevel();
        int stage = level(t);
        BlockPos target = p.isAlive() ? aim(p, stage) : null;
        if (target == null) {
            if (p.isAlive()) p.displayClientMessage(net.minecraft.network.chat.Component.literal("§7Earth Drill: nothing in reach"), true);
            Abilities.fx(lvl, p.position(), 96.0D, new Packets.AbilityFx(Ability.EARTH_DRILL, FX_CANCEL, p.getId(), p.position()));
            return;
        }
        launch(p, lvl, target, stage);
    }

    private void launch(ServerPlayer p, ServerLevel lvl, BlockPos target, int stage) {
        double br = BOULDER[stage - 1];
        Vec3 core = Vec3.atCenterOf(target).add(0.0D, hover(br), 0.0D);
        Task t = new Task(lvl, p.getUUID(), stage, target, core);
        Abilities.cooldown(p, Ability.EARTH_DRILL, 60);
        // the ground round the target: each column's top block, down to six below the target's height
        double radius = RADIUS[stage - 1];
        int r = (int) Math.ceil(radius);
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        List<BlockPos> found = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                mp.set(target.getX() + dx, target.getY() + 3, target.getZ() + dz);
                if (!lvl.isLoaded(mp)) continue;
                while (mp.getY() > target.getY() - 6 && lvl.getBlockState(mp).isAir()) mp.move(0, -1, 0);
                BlockState st = lvl.getBlockState(mp);
                if (Spell.breakable(lvl, mp, st)) found.add(mp.immutable());
            }
        }
        Collections.shuffle(found, new Random(target.asLong()));
        int n = Math.min(found.size(), MAX_BLOCKS[stage - 1]);
        long[] l = new long[n];
        int[] ids = new int[n + 1];
        ids[0] = MAX_BLOCKS[stage - 1];
        for (int i = 0; i < n; i++) {
            BlockPos b = found.get(i);
            l[i] = b.asLong();
            ids[i + 1] = Block.getId(lvl.getBlockState(b));
            Crater.setQuiet(lvl, b, Blocks.AIR.defaultBlockState());
        }
        tasks.add(t);
        Abilities.fx(lvl, core, 256.0D, new Packets.AbilityFx(Ability.EARTH_DRILL.ordinal(), FX_LAUNCH, p.getId(),
                target.getX(), target.getY(), target.getZ(), new float[]{(float) core.x, (float) core.y, (float) core.z, stage}, ids, l));
        lvl.sendParticles(ParticleTypes.SONIC_BOOM, core.x, core.y, core.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        lvl.sendParticles(ParticleTypes.ELECTRIC_SPARK, core.x, core.y, core.z, 20, 0.4D, 0.4D, 0.4D, 0.1D);
        Vec3 c = Vec3.atCenterOf(target);
        lvl.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 2.0F, 0.5F);
        lvl.playSound(null, c.x, c.y, c.z, SoundEvents.DEEPSLATE_BREAK, SoundSource.PLAYERS, 2.0F, 0.5F);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.8F, 0.6F);
        // the ground jumps under everyone standing on it
        float mult = MULT[stage - 1];
        for (LivingEntity e : Spell.around(p, c, radius * 1.25D)) {
            e.push(0.0D, 0.48D, 0.0D);
            e.hurtMarked = true;
            Spell.hurt(e, p, 4.0F * mult);
        }
    }

    @Override
    public void tick(MinecraftServer server) {
        if (tasks.isEmpty()) return;
        Iterator<Task> it = tasks.iterator();
        while (it.hasNext()) {
            Task t = it.next();
            if (step(server, t)) it.remove();
        }
    }

    /** One tick of a drill; true once it's finished. */
    private boolean step(MinecraftServer server, Task t) {
        t.age++;
        ServerLevel lvl = t.level;
        ServerPlayer owner = server.getPlayerList().getPlayer(t.owner);
        Vec3 c = Vec3.atCenterOf(t.target);
        float mult = MULT[t.lvl - 1];
        double br = BOULDER[t.lvl - 1];
        if (t.age < IMPACT) {
            if (t.age % 20 == 0) lvl.playSound(null, t.core.x, t.core.y, t.core.z, SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 2.5F, 0.4F + t.age * 0.004F);
            if (t.age % 30 == 5) lvl.playSound(null, t.core.x, t.core.y, t.core.z, SoundEvents.BLAZE_BURN, SoundSource.PLAYERS, 2.5F, 0.5F);
            if (t.age > ASSEMBLY_END && t.age % 4 == 0) {
                lvl.sendParticles(ParticleTypes.FLAME, t.core.x, t.core.y - br, t.core.z, 4, br * 0.4D, br * 0.6D, br * 0.4D, 0.05D);
                lvl.sendParticles(new DustParticleOptions(RED, 2.2F), t.core.x, t.core.y - br, t.core.z, 4, br * 0.5D, br, br * 0.5D, 0.02D);
            }
            if (t.age == ASSEMBLY_END) {
                lvl.playSound(null, t.core.x, t.core.y, t.core.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 3.0F, 0.5F);
                lvl.playSound(null, t.core.x, t.core.y, t.core.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 3.0F, 0.5F);
            }
            if (t.age == SPIN_END) {
                lvl.playSound(null, t.core.x, t.core.y, t.core.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 3.0F, 0.5F);
                lvl.playSound(null, t.core.x, t.core.y, t.core.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 3.0F, 0.5F);
            }
            // the drill's tip on the way down burns through anything under it
            if (t.age > SPIN_END && owner != null) {
                double u = (t.age - SPIN_END) / (double) (IMPACT - SPIN_END);
                Vec3 tip = t.core.add(0.0D, -3.2D * br, 0.0D).lerp(c, u * u);
                for (LivingEntity e : Spell.around(owner, tip, br + 1.5D)) Spell.hurt(e, owner, 10.0F * mult);
            }
            return false;
        }
        if (t.age == IMPACT) impact(t, owner, c, mult);
        if (t.cols != null && t.col < t.cols.length / 4) carve(t);
        return t.age >= END && (t.cols == null || t.col >= t.cols.length / 4);
    }

    private void impact(Task t, ServerPlayer owner, Vec3 c, float mult) {
        ServerLevel lvl = t.level;
        int pr = PIT_R[t.lvl - 1], pd = PIT_D[t.lvl - 1];
        lvl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 1.0D, c.z, 4, pr * 0.3D, 1.0D, pr * 0.3D, 0.0D);
        lvl.sendParticles(ParticleTypes.LAVA, c.x, c.y + 1.0D, c.z, 30, pr * 0.3D, 0.5D, pr * 0.3D, 0.0D);
        lvl.sendParticles(new DustParticleOptions(RED, 2.5F), c.x, c.y + 1.0D, c.z, 60, pr * 0.4D, 1.5D, pr * 0.4D, 0.1D);
        lvl.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 4.0F, 0.5F);
        lvl.playSound(null, c.x, c.y, c.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 3.5F, 0.7F);
        lvl.playSound(null, c.x, c.y, c.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 3.0F, 0.6F);
        lvl.playSound(null, c.x, c.y, c.z, SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 3.0F, 0.6F);
        Abilities.fx(lvl, c, 256.0D, new Packets.AbilityFx(Ability.EARTH_DRILL, FX_IMPACT, -1, c, pr, pd, t.lvl));
        if (owner != null) {
            double reach = pr * 1.45D;
            for (LivingEntity e : Spell.around(owner, c, reach)) {
                double d = e.position().distanceTo(c);
                float dmg = (float) Math.max(35.0D, (1.0D - d / reach) * 75.0D + 25.0D) * mult;
                if (Spell.hurt(e, owner, dmg)) Spell.knock(e, c, Math.min(4.0D, 0.6D * mult), 0.85D);
            }
        }
        // the pit's columns, nearest the middle first
        List<int[]> cols = new ArrayList<>();
        for (int dx = -pr; dx <= pr; dx++) {
            for (int dz = -pr; dz <= pr; dz++) {
                int depth = pitDepth(dx, dz, pr, pd);
                if (depth <= 0) continue;
                int x = t.target.getX() + dx, z = t.target.getZ() + dz;
                int top = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                top = Math.min(top, t.target.getY() + 8);
                cols.add(new int[]{x, z, top, Math.max(1, top - t.target.getY() + depth), dx * dx + dz * dz});
            }
        }
        cols.sort((a, b) -> Integer.compare(a[4], b[4]));
        t.cols = new int[cols.size() * 4];
        for (int i = 0; i < cols.size(); i++) System.arraycopy(cols.get(i), 0, t.cols, i * 4, 4);
    }

    /** Hollows out the pit a few thousand blocks a tick (quietly; the changes go out by section). */
    private void carve(Task t) {
        ServerLevel lvl = t.level;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        int budget = CARVE_PER_TICK;
        int bottomLimit = lvl.getMinBuildHeight() + 1;
        while (budget > 0 && t.col < t.cols.length / 4) {
            int x = t.cols[t.col * 4], z = t.cols[t.col * 4 + 1], top = t.cols[t.col * 4 + 2], depth = t.cols[t.col * 4 + 3];
            int bottom = Math.max(bottomLimit, top - depth + 1);
            if (t.colY == Integer.MIN_VALUE) t.colY = top;
            if (!lvl.hasChunk(x >> 4, z >> 4)) { t.col++; t.colY = Integer.MIN_VALUE; continue; }
            while (budget > 0 && t.colY >= bottom) {
                mp.set(x, t.colY, z);
                BlockState st = lvl.getBlockState(mp);
                if (!st.isAir() && Spell.breakable(lvl, mp, st)) {
                    // the bottom and walls are seared
                    boolean floor = t.colY == bottom;
                    Crater.setQuiet(lvl, mp, floor && lvl.random.nextInt(5) == 0 ? Blocks.MAGMA_BLOCK.defaultBlockState()
                            : floor && lvl.random.nextInt(3) == 0 ? Blocks.BLACKSTONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                    budget--;
                }
                t.colY--;
                budget--;
            }
            if (t.colY < bottom) { t.col++; t.colY = Integer.MIN_VALUE; }
        }
    }

    @Override
    public void forget(UUID id) {
        charging.remove(id);
    }

    @Override
    public void reset() {
        charging.clear();
        tasks.clear();
    }
}
