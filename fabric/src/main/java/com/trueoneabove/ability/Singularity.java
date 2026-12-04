package com.trueoneabove.ability;

import com.trueoneabove.Sfx;
import com.trueoneabove.Crater;
import com.trueoneabove.Packets;
import com.trueoneabove.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Singularity (ported from God Wand): hold Alt to fold a violet star together, let go to throw it. Where it lands
 * the ground bursts up into a sphere of stone hanging round the star; five seconds later (or as soon as you tap Alt)
 * it all slams back where it was, and whatever stood inside is crushed. The ground ends up as it was.
 */
public final class Singularity extends Power {
    public static final int FX_CHARGE = 0, FX_LEVEL = 1, FX_FIRE = 2, FX_LAND = 3, FX_SNAP = 4, FX_DONE = 5, FX_CANCEL = 6;
    public static final int HOLD_END = 105, SNAP = 112, RESTORE = 131, EARLY_RETURN = 4;

    public static int level(int ticks) { return ticks >= 45 ? 3 : ticks >= 20 ? 2 : 1; }

    private static final int[] RADIUS = Platform.ANDROID ? new int[]{5, 9, 13} : new int[]{5, 10, 16};
    private static final int SHOWN = Platform.ANDROID ? 320 : 700;
    private static final int PER_TICK = Platform.ANDROID ? 700 : 2500;
    private static final int VIOLET = 0xFF00F2;

    private final Set<UUID> charging = new HashSet<>();

    private static final class Orb {
        final ServerLevel level;
        final UUID owner;
        final int id, lvl;
        Vec3 pos, vel;
        int age;

        Orb(ServerLevel level, UUID owner, int id, int lvl, Vec3 pos, Vec3 vel) {
            this.level = level; this.owner = owner; this.id = id; this.lvl = lvl; this.pos = pos; this.vel = vel;
        }
    }

    private static final class Task {
        final ServerLevel level;
        final UUID owner;
        final int id, lvl, r;
        final BlockPos center;
        final Vec3 orb;
        final List<BlockPos> shown = new ArrayList<>(), inside = new ArrayList<>();
        final List<BlockState> shownState = new ArrayList<>(), insideState = new ArrayList<>();
        int age, removed, restored = -1, snapAt = -1;
        boolean early;

        Task(ServerLevel level, UUID owner, int id, int lvl, int r, BlockPos center) {
            this.level = level; this.owner = owner; this.id = id; this.lvl = lvl; this.r = r; this.center = center;
            this.orb = Vec3.atCenterOf(center).add(0.0D, 3.8D + r * 0.35D, 0.0D);
        }
    }

    private final List<Orb> orbs = new ArrayList<>();
    private final List<Task> tasks = new ArrayList<>();
    private int nextId = 1;

    public static Vec3 holdPoint(ServerPlayer p) {
        return p.getEyePosition().add(p.getViewVector(1.0F).scale(2.15D)).add(0.0D, -0.16D, 0.0D);
    }

    // ------------------------------------------------------------------ Alt

    @Override
    public void press(ServerPlayer p) {
        // a tap while your star still holds the ground up brings it all down at once
        for (Task t : tasks) {
            if (t.owner.equals(p.getUUID()) && t.snapAt < 0) {
                snap(t, true);
                return;
            }
        }
        if (!Abilities.ready(p, Ability.SINGULARITY)) return;
        charging.add(p.getUUID());
        ServerLevel lvl = p.level();
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.PULSE.get(), SoundSource.PLAYERS, 0.6F, Sfx.p(1.6F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.WHOOSH.get(), SoundSource.PLAYERS, 0.25F, Sfx.p(1.8F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.GW_BLUE_APPEAR.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
        Abilities.fx(lvl, p.position(), 96.0D, new Packets.AbilityFx(Ability.SINGULARITY, FX_CHARGE, p.getId(), holdPoint(p)));
    }

    @Override
    public void hold(ServerPlayer p, int t) {
        if (!charging.contains(p.getUUID())) return;
        ServerLevel lvl = p.level();
        Vec3 hp = holdPoint(p);
        if (t % 3 == 0) {
            for (int i = 0; i < 2; i++) {
                double a = lvl.getRandom().nextDouble() * Math.PI * 2.0D, b = (lvl.getRandom().nextDouble() - 0.5D) * Math.PI;
                double r = 1.6D + lvl.getRandom().nextDouble();
                Vec3 from = hp.add(Math.cos(a) * Math.cos(b) * r, Math.sin(b) * r, Math.sin(a) * Math.cos(b) * r);
                Vec3 v = hp.subtract(from).scale(0.18D);
                lvl.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y, from.z, 0, v.x, v.y, v.z, 1.0D);
            }
        }
        if (t % 20 == 0) lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.CHIME.get(), SoundSource.PLAYERS, 0.4F, Sfx.p(0.6F + t * 0.012F));
        if (t == 20 || t == 45) {
            int stage = level(t);
            lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.SURGE.get(), SoundSource.PLAYERS, 0.6F, Sfx.p(1.0F + stage * 0.2F));
            Abilities.fx(lvl, p.position(), 96.0D, new Packets.AbilityFx(Ability.SINGULARITY, FX_LEVEL, p.getId(), hp, stage));
        }
    }

    @Override
    public void release(ServerPlayer p, int t) {
        if (!charging.remove(p.getUUID())) return;
        ServerLevel lvl = p.level();
        if (!p.isAlive()) {
            Abilities.fx(lvl, p.position(), 96.0D, new Packets.AbilityFx(Ability.SINGULARITY, FX_CANCEL, p.getId(), p.position()));
            return;
        }
        int stage = level(t);
        Vec3 look = p.getViewVector(1.0F);
        Vec3 from = holdPoint(p);
        Vec3 vel = look.scale(2.4D + stage * 0.35D);
        Orb o = new Orb(lvl, p.getUUID(), nextId++, stage, from, vel);
        orbs.add(o);
        Abilities.cooldown(p, Ability.SINGULARITY, 40);
        double rec = stage == 1 ? 0.45D : stage == 2 ? 0.85D : 1.35D;
        p.push(-look.x * rec, -look.y * rec * 0.4D + 0.18D, -look.z * rec);
        p.hurtMarked = true;
        lvl.sendParticles(net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFFFF), from.x, from.y, from.z, 2, 0.1D, 0.1D, 0.1D, 0.0D);
        lvl.sendParticles(ParticleTypes.SONIC_BOOM, from.x, from.y, from.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        lvl.sendParticles(new DustParticleOptions(VIOLET, 1.5F), from.x, from.y, from.z, 20, 0.3D, 0.3D, 0.3D, 0.2D);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.SURGE.get(), SoundSource.PLAYERS, 0.75F, Sfx.p(1.3F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.CRACK.get(), SoundSource.PLAYERS, 0.7F, Sfx.p(1.8F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.BOOM.get(), SoundSource.PLAYERS, 0.5F, Sfx.p(1.6F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.GW_RED_FIRE.get(), SoundSource.PLAYERS, 0.9F, 1.0F);
        Abilities.fx(lvl, from, 256.0D, new Packets.AbilityFx(Ability.SINGULARITY.ordinal(), FX_FIRE, p.getId(), from.x, from.y, from.z,
                new float[]{(float) vel.x, (float) vel.y, (float) vel.z, stage}, new int[]{o.id}, null));
    }

    // ------------------------------------------------------------------ every tick

    @Override
    public void tick(MinecraftServer server) {
        if (!orbs.isEmpty()) tickOrbs(server);
        if (tasks.isEmpty()) return;
        Iterator<Task> it = tasks.iterator();
        while (it.hasNext()) {
            Task t = it.next();
            if (tickTask(t)) it.remove();
        }
    }

    private void tickOrbs(MinecraftServer server) {
        Iterator<Orb> it = orbs.iterator();
        while (it.hasNext()) {
            Orb o = it.next();
            ServerPlayer owner = server.getPlayerList().getPlayer(o.owner);
            if (owner == null || owner.level() != o.level || ++o.age > 200 || !o.level.isLoaded(BlockPos.containing(o.pos))) {
                Abilities.fx(o.level, o.pos, 256.0D, new Packets.AbilityFx(Ability.SINGULARITY.ordinal(), FX_LAND, -1,
                        o.pos.x, o.pos.y, o.pos.z, new float[]{0, 0, 0}, new int[]{o.id, -1}, null));
                it.remove();
                continue;
            }
            Vec3 to = o.pos.add(o.vel);
            BlockHitResult bh = o.level.clip(new ClipContext(o.pos, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
            double bt = bh.getType() == HitResult.Type.MISS ? 2.0D : o.pos.distanceTo(bh.getLocation()) / Math.max(1.0E-6D, o.vel.length());
            LivingEntity hitE = null;
            double best = bt;
            for (LivingEntity e : o.level.getEntitiesOfClass(LivingEntity.class, new AABB(o.pos, to).inflate(1.5D), e -> Spell.target(e, owner))) {
                var clip = e.getBoundingBox().inflate(0.5D).clip(o.pos, to);
                if (clip.isPresent()) {
                    double tt = o.pos.distanceTo(clip.get()) / Math.max(1.0E-6D, o.vel.length());
                    if (tt < best) { best = tt; hitE = e; }
                }
            }
            if (hitE != null) {
                land(o, owner, hitE.blockPosition().below());
                it.remove();
            } else if (bh.getType() != HitResult.Type.MISS) {
                land(o, owner, bh.getBlockPos());
                it.remove();
            } else {
                o.pos = to;
                if (o.age % 2 == 0) o.level.sendParticles(new DustParticleOptions(VIOLET, 1.2F), o.pos.x, o.pos.y, o.pos.z, 2, 0.1D, 0.1D, 0.1D, 0.0D);
            }
        }
    }

    /** The star lands: the ground inside the sphere is taken up (quietly) and the clients draw it hanging in the air. */
    private void land(Orb o, ServerPlayer owner, BlockPos center) {
        ServerLevel lvl = o.level;
        int r = RADIUS[o.lvl - 1];
        Task t = new Task(lvl, o.owner, o.id, o.lvl, r, center);
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos(), np = new BlockPos.MutableBlockPos();
        List<BlockPos> surface = new ArrayList<>();
        List<BlockState> surfaceState = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                int y = center.getY() + dy;
                if (y < lvl.getMinY() || y >= (lvl.getMaxY() + 1)) continue;
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dy * dy + dz * dz > r * r) continue;
                    mp.set(center.getX() + dx, y, center.getZ() + dz);
                    if (!lvl.isLoaded(mp)) continue;
                    BlockState st = lvl.getBlockState(mp);
                    if (!Spell.breakable(lvl, mp, st)) continue;
                    boolean open = false;
                    for (Direction d : Direction.values()) {
                        BlockState n = lvl.getBlockState(np.setWithOffset(mp, d));
                        if (!n.isSolidRender()) { open = true; break; }
                    }
                    if (open) { surface.add(mp.immutable()); surfaceState.add(st); }
                    else { t.inside.add(mp.immutable()); t.insideState.add(st); }
                }
            }
        }
        // only so many are drawn flying; the rest just vanish with the inside
        java.util.Random rnd = new java.util.Random(center.asLong());
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < surface.size(); i++) order.add(i);
        java.util.Collections.shuffle(order, rnd);
        for (int k = 0; k < order.size(); k++) {
            int i = order.get(k);
            if (k < SHOWN) { t.shown.add(surface.get(i)); t.shownState.add(surfaceState.get(i)); }
            else { t.inside.add(surface.get(i)); t.insideState.add(surfaceState.get(i)); }
        }
        for (int i = 0; i < t.shown.size(); i++) Crater.setQuiet(lvl, t.shown.get(i), Blocks.AIR.defaultBlockState());
        tasks.add(t);

        long[] l = new long[t.shown.size()];
        int[] n = new int[t.shown.size() + 2];
        n[0] = o.id;
        n[1] = r;
        for (int i = 0; i < l.length; i++) { l[i] = t.shown.get(i).asLong(); n[i + 2] = Block.getId(t.shownState.get(i)); }
        Abilities.fx(lvl, t.orb, 256.0D, new Packets.AbilityFx(Ability.SINGULARITY.ordinal(), FX_LAND, owner.getId(),
                center.getX(), center.getY(), center.getZ(), new float[]{(float) t.orb.x, (float) t.orb.y, (float) t.orb.z, o.lvl}, n, l));

        Vec3 c = Vec3.atCenterOf(center);
        lvl.sendParticles(net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFFFF), t.orb.x, t.orb.y, t.orb.z, 4, 0.2D, 0.2D, 0.2D, 0.0D);
        lvl.sendParticles(ParticleTypes.SONIC_BOOM, t.orb.x, t.orb.y, t.orb.z, 2, 0.1D, 0.1D, 0.1D, 0.0D);
        lvl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 3, 1.0D, 1.0D, 1.0D, 0.0D);
        lvl.sendParticles(new DustParticleOptions(VIOLET, 1.8F), t.orb.x, t.orb.y, t.orb.z, 60, 1.5D, 1.5D, 1.5D, 0.45D);
        lvl.playSound(null, c.x, c.y, c.z, Sfx.BOOM.get(), SoundSource.PLAYERS, 3.5F, Sfx.p(0.6F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.CRACK.get(), SoundSource.PLAYERS, 3.0F, Sfx.p(0.8F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.ZAP.get(), SoundSource.PLAYERS, 2.8F, Sfx.p(0.7F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.GW_DOMINION_IMPACT.get(), SoundSource.PLAYERS, 3.0F, 1.0F);
        double reach = r * 1.25D;
        for (LivingEntity e : Spell.around(owner, c, reach)) {
            Vec3 d = e.position().subtract(c);
            double len = d.length();
            if (len < 0.1D) continue;
            Vec3 v = d.normalize().scale((1.0D - len / reach) * 2.2D).add(0.0D, 0.55D, 0.0D);
            e.push(v.x, v.y, v.z);
            e.hurtMarked = true;
        }
        owner.sendSystemMessage(Component.literal("§dDeployed. Tap Alt to collapse."), true);
    }

    /** One tick of a landed star; true when it's finished. */
    private boolean tickTask(Task t) {
        t.age++;
        ServerLevel lvl = t.level;
        // the inside goes a few thousand blocks a tick
        if (t.restored < 0 && t.removed < t.inside.size()) {
            int end = Math.min(t.inside.size(), t.removed + PER_TICK);
            for (int i = t.removed; i < end; i++) Crater.setQuiet(lvl, t.inside.get(i), Blocks.AIR.defaultBlockState());
            t.removed = end;
        }
        if (t.restored >= 0) return restoreSome(t);
        if (t.snapAt < 0) {
            if (t.age <= HOLD_END && t.age % 4 == 0) {
                lvl.sendParticles(new DustParticleOptions(VIOLET, 1.5F), t.orb.x, t.orb.y, t.orb.z, 6, 0.8D, 0.8D, 0.8D, 0.3D);
            }
            if (t.age == HOLD_END + 1) lvl.playSound(null, t.orb.x, t.orb.y, t.orb.z, Sfx.SURGE.get(), SoundSource.BLOCKS, 0.55F, Sfx.p(1.5F));
            if (t.age > HOLD_END && t.age < SNAP && t.age % 2 == 0) {
                lvl.sendParticles(ParticleTypes.ELECTRIC_SPARK, t.orb.x, t.orb.y, t.orb.z, 4, t.r * 0.4D, t.r * 0.3D, t.r * 0.4D, 0.04D);
            }
            if (t.age >= SNAP) snap(t, false);
            return false;
        }
        if (t.age >= t.snapAt + (t.early ? EARLY_RETURN : RESTORE - SNAP)) beginRestore(t);
        return false;
    }

    private void snap(Task t, boolean early) {
        if (t.snapAt >= 0) return;
        t.snapAt = t.age;
        t.early = early;
        ServerLevel lvl = t.level;
        Vec3 c = Vec3.atCenterOf(t.center);
        Abilities.fx(lvl, t.orb, 256.0D, new Packets.AbilityFx(Ability.SINGULARITY.ordinal(), FX_SNAP, -1, c.x, c.y, c.z,
                new float[]{early ? 1 : 0}, new int[]{t.id}, null));
        if (!early) {
            lvl.playSound(null, t.orb.x, t.orb.y, t.orb.z, Sfx.CRACK.get(), SoundSource.BLOCKS, 0.9F, Sfx.p(1.6F));
            lvl.playSound(null, t.orb.x, t.orb.y, t.orb.z, Sfx.POWER_DOWN.get(), SoundSource.BLOCKS, 0.45F, Sfx.p(1.8F));
            return;
        }
        lvl.playSound(null, t.orb.x, t.orb.y, t.orb.z, Sfx.CRACK.get(), SoundSource.BLOCKS, 0.4F, Sfx.p(1.8F));
        lvl.playSound(null, t.orb.x, t.orb.y, t.orb.z, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 0.45F, 1.6F);
        lvl.playSound(null, c.x, c.y, c.z, Sfx.SLAM.get(), SoundSource.PLAYERS, 0.65F, Sfx.p(0.8F));
        ServerPlayer owner = lvl.getServer().getPlayerList().getPlayer(t.owner);
        if (owner == null) return;
        // collapsed early: everything inside is dragged in and down as it slams shut
        double reach = t.r * 1.15D;
        for (LivingEntity e : Spell.around(owner, c, reach)) {
            double d = e.position().distanceTo(c);
            float dmg = (float) Math.max(45.0D, (1.0D - d / reach) * 80.0D + 45.0D);
            Spell.hurt(e, owner, dmg);
            Vec3 in = c.subtract(e.position());
            Vec3 v = (in.lengthSqr() > 1.0E-4D ? in.normalize().scale(1.9D) : Vec3.ZERO).add(0.0D, -0.9D, 0.0D);
            e.setDeltaMovement(v);
            e.hurtMarked = true;
        }
    }

    private void beginRestore(Task t) {
        t.restored = 0;
        ServerLevel lvl = t.level;
        Vec3 c = Vec3.atCenterOf(t.center);
        Abilities.fx(lvl, t.orb, 256.0D, new Packets.AbilityFx(Ability.SINGULARITY.ordinal(), FX_DONE, -1, c.x, c.y, c.z,
                new float[]{(float) t.orb.x, (float) t.orb.y, (float) t.orb.z, t.r}, new int[]{t.id}, null));
        // the drawn blocks land back this tick, so the real ones must too
        for (int i = 0; i < t.shown.size(); i++) putBack(lvl, t.shown.get(i), t.shownState.get(i));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.SLAM.get(), SoundSource.BLOCKS, 3.0F, Sfx.p(1.4F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.CRACK.get(), SoundSource.BLOCKS, 3.2F, Sfx.p(1.7F));
        lvl.playSound(null, c.x, c.y, c.z, Sfx.ZAP.get(), SoundSource.BLOCKS, 3.0F, Sfx.p(1.35F));
        lvl.playSound(null, c.x, c.y, c.z, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 2.0F, 0.8F);
        lvl.sendParticles(net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFFFF), t.orb.x, t.orb.y, t.orb.z, 4, 0.4D, 0.4D, 0.4D, 0.0D);
        lvl.sendParticles(ParticleTypes.SONIC_BOOM, t.orb.x, t.orb.y, t.orb.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        ServerPlayer owner = lvl.getServer().getPlayerList().getPlayer(t.owner);
        if (owner == null) return;
        if (!t.early) owner.sendSystemMessage(Component.literal("§dCollapsed!"), true);
        // whatever was inside is crushed as the ground closes on it
        for (LivingEntity e : Spell.around(owner, c, t.r * 1.05D)) {
            BlockPos feet = e.blockPosition(), eye = BlockPos.containing(e.getEyePosition());
            boolean buried = lvl.getBlockState(feet).isSolidRender() || lvl.getBlockState(eye).isSolidRender();
            Spell.hurt(e, owner, buried ? 105.0F : 70.0F);
        }
    }

    /** Puts back the inside, a few thousand blocks a tick; true once done. */
    private boolean restoreSome(Task t) {
        int end = Math.min(t.removed, t.restored + PER_TICK);
        for (int i = t.restored; i < end; i++) putBack(t.level, t.inside.get(i), t.insideState.get(i));
        t.restored = end;
        return t.restored >= t.removed;
    }

    /** Into air or a fluid that ran in; anything built there meanwhile stays, and the block drops instead. */
    private static void putBack(ServerLevel lvl, BlockPos p, BlockState st) {
        BlockState now = lvl.getBlockState(p);
        if (now.isAir() || now.getBlock() instanceof LiquidBlock) Crater.setQuiet(lvl, p, st);
        else if (!now.equals(st)) Block.dropResources(st, lvl, p);
    }

    private void restoreAll(UUID only) {
        Iterator<Task> it = tasks.iterator();
        while (it.hasNext()) {
            Task t = it.next();
            if (only != null && !only.equals(t.owner)) continue;
            if (t.restored < 0) {
                for (int i = 0; i < t.shown.size(); i++) putBack(t.level, t.shown.get(i), t.shownState.get(i));
                t.restored = 0;
            }
            for (int i = t.restored; i < t.removed; i++) putBack(t.level, t.inside.get(i), t.insideState.get(i));
            Abilities.fx(t.level, t.orb, 256.0D, new Packets.AbilityFx(Ability.SINGULARITY.ordinal(), FX_DONE, -1,
                    t.center.getX(), t.center.getY(), t.center.getZ(), new float[]{(float) t.orb.x, (float) t.orb.y, (float) t.orb.z, 0},
                    new int[]{t.id}, null));
            it.remove();
        }
    }

    @Override
    public void forget(UUID id) {
        charging.remove(id);
        orbs.removeIf(o -> o.owner.equals(id));
        restoreAll(id);
    }

    @Override
    public void stopping(MinecraftServer server) {
        restoreAll(null);
    }

    @Override
    public void reset() {
        charging.clear();
        orbs.clear();
        tasks.clear();
    }
}
