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
import net.minecraft.world.entity.LivingEntity;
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
 * Supernova (ported from God Wand): hold Alt for seven seconds and let go. A black star opens twenty blocks over the
 * spot you aimed at when you started; for twelve seconds it peels the ground up into a burning disk round itself and
 * drags everything nearby in, then swallows the disk, falls silent and detonates, leaving a vast crater.
 */
public final class Supernova extends Power {
    public static final int FX_CHARGE = 0, FX_CANCEL = 1, FX_CAST = 2, FX_PEEL = 3, FX_BOOM = 4;
    public static final int CHARGE = 140, PEEL_END = 250, SWALLOW_END = 326, IMPACT = 344, DETONATION = 348, END = 628;
    public static final double HEIGHT = 20.0D, BLAST = 96.0D;
    /** The ground peeled up into the disk: how far out it reaches, and how many of its blocks are shown flying. */
    public static final double PEEL_R = Platform.ANDROID ? 36.0D : 55.0D;
    private static final int SHOWN = Platform.ANDROID ? 700 : 1800;
    private static final int PEEL_PER_TICK = Platform.ANDROID ? 250 : 700;
    private static final int CRATER_R = Platform.ANDROID ? 40 : 72, CRATER_D = Platform.ANDROID ? 17 : 31;
    /** Anything this weak dies outright in the star's heart or the blast. */
    private static final float INSTANT_KILL = 50.0F;

    /** smoothstep of where t sits between a and b. */
    public static float phase(double t, double a, double b) {
        float x = (float) Math.max(0.0D, Math.min(1.0D, (t - a) / (b - a)));
        return x * x * (3.0F - 2.0F * x);
    }

    private static final class Charge {
        final BlockPos ground;
        Charge(BlockPos ground) { this.ground = ground; }
    }

    private static final class Task {
        final ServerLevel level;
        final UUID owner;
        final int id;
        final BlockPos ground;
        final Vec3 core;
        /** Columns to peel, nearest first: dx, dz. */
        final int[] cols;
        int next, age, shown;
        final List<Long> batchPos = new ArrayList<>();
        final List<Integer> batchState = new ArrayList<>();

        Task(ServerLevel level, UUID owner, int id, BlockPos ground, Vec3 core, int[] cols) {
            this.level = level; this.owner = owner; this.id = id; this.ground = ground; this.core = core; this.cols = cols;
        }
    }

    private final Map<UUID, Charge> charges = new HashMap<>();
    private final List<Task> tasks = new ArrayList<>();
    private int nextId = 1;
    private static int[] peelCols;

    /** The columns of the peel, nearest the middle first (dx, dz pairs). */
    private static int[] peelCols() {
        if (peelCols != null) return peelCols;
        int r = (int) Math.ceil(PEEL_R);
        List<int[]> l = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) if (dx * dx + dz * dz <= PEEL_R * PEEL_R) l.add(new int[]{dx, dz, dx * dx + dz * dz});
        l.sort((a, b) -> Integer.compare(a[2], b[2]));
        int[] c = new int[l.size() * 2];
        for (int i = 0; i < l.size(); i++) { c[i * 2] = l.get(i)[0]; c[i * 2 + 1] = l.get(i)[1]; }
        return peelCols = c;
    }

    /** The ground under the caster's aim: what they look at up to 180 blocks off, else the ground 120 blocks ahead. */
    private static BlockPos findTarget(ServerPlayer p) {
        HitResult hr = p.pick(180.0D, 1.0F, false);
        BlockPos b;
        if (hr.getType() == HitResult.Type.BLOCK) {
            b = ((BlockHitResult) hr).getBlockPos();
        } else {
            b = BlockPos.containing(p.getEyePosition().add(p.getViewVector(1.0F).scale(120.0D)));
        }
        ServerLevel lvl = p.serverLevel();
        if (!lvl.hasChunk(b.getX() >> 4, b.getZ() >> 4)) return null;
        BlockPos.MutableBlockPos m = b.mutable();
        m.setY(Math.min(m.getY(), lvl.getMaxBuildHeight() - 1));
        while (m.getY() > lvl.getMinBuildHeight() && lvl.getBlockState(m).isAir()) m.move(0, -1, 0);
        return m.immutable();
    }

    @Override
    public void press(ServerPlayer p) {
        if (!Abilities.ready(p, Ability.SUPERNOVA)) return;
        BlockPos g = findTarget(p);
        if (g == null) {
            p.displayClientMessage(Component.literal("§7Supernova: nothing in reach"), true);
            return;
        }
        charges.put(p.getUUID(), new Charge(g));
        Vec3 core = Vec3.atCenterOf(g).add(0.0D, HEIGHT, 0.0D);
        ServerLevel lvl = p.serverLevel();
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.POWER_UP.get(), SoundSource.PLAYERS, 1.0F, Sfx.p(0.5F));
        lvl.playSound(null, core.x, core.y, core.z, Sfx.HUM.get(), SoundSource.PLAYERS, 1.5F, Sfx.p(0.5F));
        lvl.playSound(null, core.x, core.y, core.z, Sfx.GW_SUPERNOVA_SEQUENCE.get(), SoundSource.PLAYERS, 30.0F, 1.0F);
        Packets.AbilityFx m = new Packets.AbilityFx(Ability.SUPERNOVA, FX_CHARGE, p.getId(), core);
        Abilities.fx(lvl, core, 320.0D, m);
        if (core.distanceToSqr(p.position()) > 300.0D * 300.0D) Abilities.fx(lvl, p.position(), 16.0D, m);
    }

    @Override
    public void hold(ServerPlayer p, int t) {
        Charge ch = charges.get(p.getUUID());
        if (ch == null) return;
        ServerLevel lvl = p.serverLevel();
        Vec3 core = Vec3.atCenterOf(ch.ground).add(0.0D, HEIGHT, 0.0D);
        if (t < CHARGE && t % 20 == 0) {
            lvl.playSound(null, core.x, core.y, core.z, Sfx.HUM.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.5F + t / (float) CHARGE * 0.5F));
            lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.SURGE.get(), SoundSource.PLAYERS, 0.5F, Sfx.p(0.5F + t / (float) CHARGE));
        }
        if (t < CHARGE && t % 4 == 0) {
            lvl.sendParticles(ParticleTypes.REVERSE_PORTAL, core.x, core.y, core.z, 6, 2.0D, 2.0D, 2.0D, 0.2D);
        }
        if (t == CHARGE) {
            p.displayClientMessage(Component.literal("§5Supernova ready: let go"), true);
            lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.AWAKEN.get(), SoundSource.PLAYERS, 0.6F, Sfx.p(1.4F));
        }
    }

    @Override
    public void release(ServerPlayer p, int t) {
        Charge ch = charges.remove(p.getUUID());
        if (ch == null) return;
        ServerLevel lvl = p.serverLevel();
        Vec3 core = Vec3.atCenterOf(ch.ground).add(0.0D, HEIGHT, 0.0D);
        if (t < CHARGE || !p.isAlive()) {
            if (p.isAlive()) p.displayClientMessage(Component.literal("§7Supernova: hold Alt for 7 seconds"), true);
            Sfx.stop(lvl, core, 640.0D, Sfx.GW_SUPERNOVA_SEQUENCE);
            lvl.playSound(null, core.x, core.y, core.z, Sfx.POWER_DOWN.get(), SoundSource.PLAYERS, 2.0F, Sfx.p(0.6F));
            Abilities.fx(lvl, core, 320.0D, new Packets.AbilityFx(Ability.SUPERNOVA, FX_CANCEL, p.getId(), core));
            return;
        }
        Abilities.cooldown(p, Ability.SUPERNOVA, 600);
        Task task = new Task(lvl, p.getUUID(), nextId++, ch.ground, core, peelCols());
        tasks.add(task);
        p.displayClientMessage(Component.literal("§5Released."), true);
        lvl.playSound(null, core.x, core.y, core.z, Sfx.AWAKEN.get(), SoundSource.PLAYERS, 6.0F, Sfx.p(0.5F));
        lvl.playSound(null, core.x, core.y, core.z, Sfx.RIFT.get(), SoundSource.PLAYERS, 4.0F, Sfx.p(0.6F));
        Abilities.fx(lvl, core, 320.0D, new Packets.AbilityFx(Ability.SUPERNOVA.ordinal(), FX_CAST, p.getId(), core.x, core.y, core.z,
                new float[]{(float) PEEL_R, ch.ground.getY()}, new int[]{task.id}, null));
    }

    @Override
    public void tick(MinecraftServer server) {
        if (tasks.isEmpty()) return;
        Iterator<Task> it = tasks.iterator();
        while (it.hasNext()) {
            Task t = it.next();
            t.age++;
            ServerPlayer owner = server.getPlayerList().getPlayer(t.owner);
            if (t.age <= PEEL_END) peel(t);
            if ((t.age & 1) == 0 || t.age == PEEL_END) sendPeel(t);
            if (t.age < IMPACT && owner != null) pull(t, owner);
            sounds(t);
            if (t.age == DETONATION) detonate(t, owner);
            if (t.age >= END) it.remove();
        }
    }

    /** How far out the ground has been torn up after age ticks. */
    public static double peelRadius(double age) {
        return 2.5D + (PEEL_R - 2.5D) * Math.pow(Math.min(1.0D, age / PEEL_END), 1.25D);
    }

    /** How deep the peel goes at h blocks from the middle (a shallow bowl, rougher further out). */
    private static int peelDepth(int x, int z, double h) {
        double k = Math.max(0.0D, 1.0D - h / PEEL_R);
        double jitter = (hash(x * 73856093L ^ z * 19349663L) - 0.5D) * 3.0D + Math.sin(x * 0.4D) * Math.cos(z * 0.4D) * 2.0D;
        return (int) Math.max(1L, Math.round(15.0D * Math.pow(k, 1.35D) + jitter));
    }

    private void peel(Task t) {
        ServerLevel lvl = t.level;
        double reach = peelRadius(t.age);
        int n = t.cols.length / 2, budget = PEEL_PER_TICK;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int gx = t.ground.getX(), gy = t.ground.getY(), gz = t.ground.getZ();
        while (t.next < n && budget > 0) {
            int dx = t.cols[t.next * 2], dz = t.cols[t.next * 2 + 1];
            double h = Math.sqrt(dx * dx + dz * dz);
            if (h > reach) break;
            t.next++;
            int x = gx + dx, z = gz + dz;
            if (!lvl.hasChunk(x >> 4, z >> 4)) continue;
            int top = Math.min(lvl.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, gy + 54);
            int bottom = Math.max(lvl.getMinBuildHeight() + 4, gy - peelDepth(x, z, h));
            boolean surface = true;
            for (int y = top; y >= bottom; y--) {
                m.set(x, y, z);
                BlockState st = lvl.getBlockState(m);
                if (st.isAir()) continue;
                if (!Spell.breakable(lvl, m, st)) { surface = false; continue; }
                // the top of each column is shown torn up into the disk; the rest just goes
                if (surface && t.shown < SHOWN && !st.canBeReplaced()) {
                    t.batchPos.add(m.asLong());
                    t.batchState.add(Block.getId(st));
                    t.shown++;
                }
                surface = false;
                Crater.setQuiet(lvl, m, Blocks.AIR.defaultBlockState());
                budget--;
            }
            if ((t.next & 15) == 0) {
                lvl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x + 0.5D, top + 1.0D, z + 0.5D, 1, 0.0D, 0.08D, 0.0D, 0.02D);
            }
        }
    }

    private void sendPeel(Task t) {
        if (t.batchPos.isEmpty()) return;
        int k = Math.min(t.batchPos.size(), 2000);
        long[] l = new long[k];
        int[] n = new int[k + 1];
        n[0] = t.id;
        for (int i = 0; i < k; i++) { l[i] = t.batchPos.get(i); n[i + 1] = t.batchState.get(i); }
        t.batchPos.subList(0, k).clear();
        t.batchState.subList(0, k).clear();
        Abilities.fx(t.level, t.core, 320.0D, new Packets.AbilityFx(Ability.SUPERNOVA.ordinal(), FX_PEEL, -1, t.core.x, t.core.y, t.core.z, null, n, l));
    }

    /** Everything near is dragged in; what reaches the heart is crushed. */
    private void pull(Task t, ServerPlayer owner) {
        double reach = PEEL_R * 1.4D;
        AABB box = new AABB(t.ground).inflate(reach, reach, reach);
        float grow = (float) Math.pow(t.age / (double) IMPACT, 1.2D);
        for (LivingEntity e : t.level.getEntitiesOfClass(LivingEntity.class, box, e -> Spell.target(e, owner))) {
            Vec3 to = t.core.subtract(e.position().add(0.0D, e.getBbHeight() * 0.5D, 0.0D));
            double d = to.length();
            if (d < 3.5D) {
                if (e.getMaxHealth() <= INSTANT_KILL) {
                    Spell.hurt(e, owner, 100000.0F);
                    t.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, e.getX(), e.getY() + 0.5D, e.getZ(), 8, 0.2D, 0.2D, 0.2D, 0.1D);
                    continue;
                }
                if (t.age % 4 == 0) Spell.hurt(e, owner, 15.0F);
                e.setDeltaMovement(to.scale(0.25D).add(e.getDeltaMovement().scale(0.6D)));
            } else {
                double speed = Math.min(1.25D, 0.18D + 0.95D * grow) * Math.min(1.0D, 12.0D / Math.max(4.0D, d) + 0.35D);
                Vec3 want = to.scale(speed / d);
                e.setDeltaMovement(e.getDeltaMovement().lerp(want, 0.3D));
            }
            e.fallDistance = 0.0F;
            e.hurtMarked = true;
        }
    }

    private void sounds(Task t) {
        ServerLevel lvl = t.level;
        Vec3 c = t.core;
        if (t.age < SWALLOW_END && t.age % 40 == 10) lvl.playSound(null, c.x, c.y, c.z, Sfx.HUM.get(), SoundSource.PLAYERS, 6.0F, Sfx.p(0.5F));
        if (t.age < PEEL_END && t.age % 16 == 0) lvl.playSound(null, c.x, c.y - HEIGHT, c.z, SoundEvents.DEEPSLATE_BREAK, SoundSource.PLAYERS, 4.0F, 0.5F);
        if (t.age == 120 || t.age == 220) lvl.playSound(null, c.x, c.y, c.z, Sfx.HEARTBEAT.get(), SoundSource.PLAYERS, 6.0F, Sfx.p(0.5F));
        if (t.age == 250) lvl.playSound(null, c.x, c.y, c.z, Sfx.WHOOSH.get(), SoundSource.PLAYERS, 5.0F, Sfx.p(0.5F));
        if (t.age == 334) {
            lvl.playSound(null, c.x, c.y, c.z, Sfx.CRACK.get(), SoundSource.PLAYERS, 6.0F, Sfx.p(1.35F));
            lvl.playSound(null, c.x, c.y, c.z, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, 5.0F, 0.7F);
            lvl.sendParticles(ParticleTypes.SONIC_BOOM, c.x, c.y, c.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            lvl.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 32, 2.5D, 1.0D, 2.5D, 0.35D);
        }
    }

    private void detonate(Task t, ServerPlayer owner) {
        ServerLevel lvl = t.level;
        Vec3 c = t.core;
        lvl.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 28, 8.0D, 8.0D, 8.0D, 0.45D);
        lvl.sendParticles(ParticleTypes.LAVA, c.x, c.y, c.z, 16, 6.0D, 6.0D, 6.0D, 0.55D);
        lvl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 6, 6.0D, 4.0D, 6.0D, 0.0D);
        lvl.playSound(null, c.x, c.y, c.z, Sfx.BOOM_HUGE.get(), SoundSource.PLAYERS, 10.0F, Sfx.p(0.45F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.THUNDER.get(), SoundSource.PLAYERS, 10.0F, Sfx.p(0.5F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.CRACK.get(), SoundSource.PLAYERS, 8.0F, Sfx.p(0.5F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.RIFT.get(), SoundSource.PLAYERS, 8.0F, Sfx.p(0.6F));
        Abilities.fx(lvl, c, 512.0D, new Packets.AbilityFx(Ability.SUPERNOVA.ordinal(), FX_BOOM, -1, c.x, c.y, c.z,
                new float[]{(float) BLAST}, new int[]{t.id}, null));
        if (owner != null) {
            double reach = BLAST + 8.0D;
            for (LivingEntity e : lvl.getEntitiesOfClass(LivingEntity.class, new AABB(t.ground).inflate(reach), e -> Spell.target(e, owner))) {
                double d = e.position().distanceTo(c);
                if (d > reach) continue;
                float dmg = (float) Math.max(80.0D, (1.0D - d / BLAST) * 380.0D + 80.0D);
                Spell.hurt(e, owner, e.getMaxHealth() <= INSTANT_KILL ? 100000.0F : dmg);
                Vec3 out = e.position().subtract(c);
                out = out.lengthSqr() < 1.0E-4D ? new Vec3(0.0D, 1.0D, 0.0D) : out.normalize();
                double k = Math.max(0.25D, 1.0D - d / reach);
                e.push(out.x * 5.8D * k, 2.2D * k, out.z * 5.8D * k);
                e.hurtMarked = true;
            }
        }
        // the crater: a deep bowl under where the star hung, its floor burnt
        Carve.bowl(lvl, t.ground.getX(), t.ground.getY(), t.ground.getZ(), CRATER_R, CRATER_D, 0.5D, 40, Carve.SCORCHED);
    }

    @Override
    public void forget(UUID id) {
        charges.remove(id);
    }

    @Override
    public void reset() {
        charges.clear();
        tasks.clear();
    }

    private static double hash(long v) {
        v ^= v >>> 33;
        v *= 0xff51afd7ed558ccdL;
        v ^= v >>> 33;
        v *= 0xc4ceb9fe1a85ec53L;
        v ^= v >>> 33;
        return (v >>> 40) / (double) (1L << 24);
    }
}
