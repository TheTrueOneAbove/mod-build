package com.trueoneabove.ability;

import com.trueoneabove.Sfx;
import com.trueoneabove.Armor;
import com.trueoneabove.Packets;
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
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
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
 * Spatial Path (ported from God Wand): a field of bent space around you. The ground in your way parts like a
 * curtain and closes behind you, arrows and fireballs glance off, mobs are held at arm's length and nothing hurts
 * you, except a warden's sonic boom, a guardian's beam and a creeper's blast.
 *
 * The blocks that part are taken out of the world (no neighbour updates, no drops) and put back as you pass;
 * clients draw them swung aside (SpatialPathClient). Everything is put back when the path is switched off, the
 * player leaves or the server stops.
 */
public final class SpatialPath extends Power {
    public static final int FX_ON = 0, FX_OFF = 1, FX_ADD = 2, FX_RESTORE = 3, FX_HIT = 4, FX_SYNC = 5;
    /** Hold Alt this long to switch the path on or off. */
    private static final int TOGGLE_HOLD = 10;
    /** The path's tunnel: how far from your line of travel the ground parts, and from where it closes again. */
    private static final double OPEN_R = 1.75D, CLOSE_R = 2.9D;
    private static final double SHIELD_R = 2.3D;
    /** Ticks from the start of a block's return until it's solid again (the client spirals it home meanwhile). */
    public static final int RETURN_TICKS = 14;
    /** Blocks lifted at most per player per tick, and in all. */
    private static final int PER_TICK = 48, MAX_LIFTED = 1500;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private final Set<UUID> on = new HashSet<>();
    private final Map<UUID, Vec3> lastPos = new HashMap<>();
    private final Map<UUID, Double> lead = new HashMap<>();
    private final Map<UUID, Integer> lastChime = new HashMap<>();

    private static final class Rec {
        final ServerLevel level;
        final BlockPos pos;
        final BlockState state;
        final UUID owner;
        int age, away, returning = -1;

        Rec(ServerLevel level, BlockPos pos, BlockState state, UUID owner) {
            this.level = level; this.pos = pos; this.state = state; this.owner = owner;
        }
    }

    /** Lifted blocks by level, then by position. */
    private final Map<ServerLevel, Map<Long, Rec>> lifted = new HashMap<>();
    private int liftedCount;

    public boolean isOn(Player p) { return on.contains(p.getUUID()); }

    // ------------------------------------------------------------------ Alt

    @Override
    public void hold(ServerPlayer p, int held) {
        if (held != TOGGLE_HOLD) return;
        if (on.contains(p.getUUID())) switchOff(p, true);
        else if (Abilities.ready(p, Ability.SPATIAL_PATH)) switchOn(p);
    }

    private void switchOn(ServerPlayer p) {
        on.add(p.getUUID());
        lastPos.put(p.getUUID(), p.position());
        Abilities.cooldown(p, Ability.SPATIAL_PATH, 20);
        ServerLevel lvl = p.level();
        p.sendSystemMessage(Component.literal("§bSpatial Path: on"), true);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.POWER_UP.get(), SoundSource.PLAYERS, 0.75F, Sfx.p(1.25F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.SURGE.get(), SoundSource.PLAYERS, 0.55F, Sfx.p(1.4F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.CHIME.get(), SoundSource.PLAYERS, 0.65F, Sfx.p(1.15F));
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.GW_GATE_COMMAND.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
        lvl.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1.0D, p.getZ(), 24, 0.5D, 0.7D, 0.5D, 0.15D);
        lvl.sendParticles(ParticleTypes.ENCHANTED_HIT, p.getX(), p.getY() + 1.0D, p.getZ(), 36, 0.6D, 0.8D, 0.6D, 0.22D);
        Abilities.fx(lvl, p.position(), 128.0D, new Packets.AbilityFx(Ability.SPATIAL_PATH, FX_ON, p.getId(), p.position()));
    }

    private void switchOff(ServerPlayer p, boolean loud) {
        if (!on.remove(p.getUUID())) return;
        lastPos.remove(p.getUUID());
        lead.remove(p.getUUID());
        ServerLevel lvl = p.level();
        // everything parted for this player starts back at once
        for (Map<Long, Rec> m : lifted.values()) for (Rec r : m.values()) if (r.owner.equals(p.getUUID())) r.away = 99;
        Abilities.fx(lvl, p.position(), 128.0D, new Packets.AbilityFx(Ability.SPATIAL_PATH, FX_OFF, p.getId(), p.position()));
        if (!loud) return;
        Abilities.cooldown(p, Ability.SPATIAL_PATH, 20);
        p.sendSystemMessage(Component.literal("§7Spatial Path: off"), true);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, 0.45F, 0.9F);
        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.POWER_DOWN.get(), SoundSource.PLAYERS, 0.55F, Sfx.p(1.2F));
        // the field lets go with a shove
        for (LivingEntity e : lvl.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(5.0D),
                e -> e != p && e.isAlive() && !e.isSpectator() && !e.isPassengerOfSameVehicle(p))) {
            Vec3 d = e.position().subtract(p.position()).normalize().scale(0.95D).add(0.0D, 0.28D, 0.0D);
            e.push(d.x, d.y, d.z);
            e.hurtMarked = true;
        }
    }

    // ------------------------------------------------------------------ every tick

    @Override
    public void tick(MinecraftServer server) {
        if (!on.isEmpty()) {
            for (UUID u : new ArrayList<>(on)) {
                ServerPlayer p = server.getPlayerList().getPlayer(u);
                if (p == null) { on.remove(u); continue; }
                if (!p.isAlive() || p.isSpectator() || Armor.atlasPieces(p) <= 0) { switchOff(p, true); continue; }
                ServerLevel lvl = p.level();
                if (p.tickCount % 30 == 0) {
                    lvl.playSound(null, p.getX(), p.getY(), p.getZ(), Sfx.HUM.get(), SoundSource.PLAYERS, 0.4F, Sfx.p(1.2F));
                    lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.RESPAWN_ANCHOR_AMBIENT, SoundSource.PLAYERS, 0.3F, 1.25F);
                }
                if (p.tickCount % 20 == 0) {
                    Abilities.fx(lvl, p.position(), 128.0D, new Packets.AbilityFx(Ability.SPATIAL_PATH, FX_SYNC, p.getId(), p.position()));
                }
                deflect(p, lvl);
                repel(p, lvl);
                part(p, lvl);
            }
        }
        if (liftedCount > 0) tickLifted();
    }

    /** How far ahead of you the path opens: further the faster you go. */
    private double leadOf(ServerPlayer p) {
        Vec3 now = p.position();
        Vec3 was = lastPos.getOrDefault(p.getUUID(), now);
        lastPos.put(p.getUUID(), now);
        double speed = Math.sqrt((now.x - was.x) * (now.x - was.x) + (now.z - was.z) * (now.z - was.z));
        double want = speed > 0.02D && speed < 4.0D ? Math.min(3.2D, speed * 7.0D) : 0.0D;
        if (p.isSprinting()) want = Math.max(want, 1.2D);
        double l = lead.getOrDefault(p.getUUID(), 0.0D);
        l += (want - l) * 0.35D;
        lead.put(p.getUUID(), l);
        return l;
    }

    /** The heading the path opens along (where you look, flattened). */
    private static Vec3 heading(Player p) {
        Vec3 v = p.getViewVector(1.0F);
        Vec3 h = new Vec3(v.x, 0.0D, v.z);
        return h.lengthSqr() < 1.0E-3D ? new Vec3(1.0D, 0.0D, 0.0D) : h.normalize();
    }

    /** Horizontal distance from c to the path's spine: from half a block behind you to lead blocks ahead. */
    static double spineDistance(Vec3 c, Vec3 at, Vec3 dir, double ahead) {
        double rx = c.x - at.x, rz = c.z - at.z;
        double t = Mth.clamp(rx * dir.x + rz * dir.z, -0.5D, ahead);
        double sx = rx - dir.x * t, sz = rz - dir.z * t;
        return Math.sqrt(sx * sx + sz * sz);
    }

    private void part(ServerPlayer p, ServerLevel lvl) {
        double ahead = 0.6D + leadOf(p);
        Vec3 at = p.position(), dir = heading(p);
        // the floor holds you up, unless you look down and sneak (then the path opens downward too)
        boolean down = p.isShiftKeyDown() && p.getXRot() > 35.0F;
        int floor = Mth.floor(at.y + 0.01D) - (down ? 2 : 0);
        int top = Mth.floor(at.y + p.getBbHeight() + 1.6D);
        int r = (int) Math.ceil(OPEN_R + ahead) + 1;
        int bx = Mth.floor(at.x), bz = Mth.floor(at.z);
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        List<Long> posList = new ArrayList<>();
        List<Integer> stateList = new ArrayList<>();
        Map<Long, Rec> mine = lifted.computeIfAbsent(lvl, k -> new HashMap<>());
        for (int x = bx - r; x <= bx + r; x++) {
            for (int z = bz - r; z <= bz + r; z++) {
                double d = spineDistance(new Vec3(x + 0.5D, at.y, z + 0.5D), at, dir, ahead);
                if (d > OPEN_R) continue;
                for (int y = floor; y <= top; y++) {
                    if (posList.size() >= PER_TICK || liftedCount >= MAX_LIFTED) break;
                    // round the tunnel's top into an arch
                    double over = y - (at.y + p.getBbHeight());
                    if (over > 0.0D && d > OPEN_R * (1.0D - over / 2.2D)) continue;
                    mp.set(x, y, z);
                    long key = mp.asLong();
                    Rec old = mine.get(key);
                    if (old != null) {
                        old.away = 0;
                        continue;
                    }
                    BlockState st = lvl.getBlockState(mp);
                    if (!canLift(lvl, mp, st)) continue;
                    BlockPos bp = mp.immutable();
                    lvl.setBlock(bp, Blocks.AIR.defaultBlockState(), FLAGS);
                    mine.put(key, new Rec(lvl, bp, st, p.getUUID()));
                    liftedCount++;
                    posList.add(key);
                    stateList.add(Block.getId(st));
                }
            }
        }
        if (!posList.isEmpty()) {
            long[] l = new long[posList.size()];
            int[] n = new int[posList.size()];
            for (int i = 0; i < l.length; i++) { l[i] = posList.get(i); n[i] = stateList.get(i); }
            Abilities.fx(lvl, at, 160.0D, new Packets.AbilityFx(Ability.SPATIAL_PATH.ordinal(), FX_ADD, p.getId(),
                    at.x, at.y, at.z, null, n, l));
            if (lvl.getGameTime() % 4 == 0) {
                lvl.playSound(null, at.x, at.y, at.z, SoundEvents.BASALT_BREAK, SoundSource.BLOCKS, 0.45F, 0.85F + lvl.getRandom().nextFloat() * 0.25F);
            }
        }
    }

    private static boolean canLift(ServerLevel lvl, BlockPos pos, BlockState st) {
        if (st.isAir() || !st.getFluidState().isEmpty() || st.hasBlockEntity()) return false;
        if (st.getDestroySpeed(lvl, pos) < 0.0F) return false;
        if (st.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || st.hasProperty(BlockStateProperties.BED_PART)) return false;
        if (st.is(Blocks.FIRE) || st.is(Blocks.SOUL_FIRE) || st.is(Blocks.NETHER_PORTAL) || st.is(Blocks.END_PORTAL)) return false;
        return lvl.getWorldBorder().isWithinBounds(pos);
    }

    private void tickLifted() {
        List<Long> back = new ArrayList<>();
        for (Map.Entry<ServerLevel, Map<Long, Rec>> e : lifted.entrySet()) {
            ServerLevel lvl = e.getKey();
            Map<Long, Rec> m = e.getValue();
            if (m.isEmpty()) continue;
            back.clear();
            Iterator<Rec> it = m.values().iterator();
            while (it.hasNext()) {
                Rec r = it.next();
                r.age++;
                if (r.returning >= 0) {
                    if (++r.returning >= RETURN_TICKS) {
                        putBack(r);
                        it.remove();
                        liftedCount--;
                    }
                    continue;
                }
                // still inside an open path (anyone's) keeps it parted
                if (r.away < 99) {
                    ServerPlayer owner = lvl.getServer().getPlayerList().getPlayer(r.owner);
                    boolean near = false;
                    if (owner != null && owner.level() == lvl && on.contains(r.owner)) {
                        Vec3 c = Vec3.atCenterOf(r.pos);
                        double dy = c.y - owner.getY();
                        near = dy > -2.5D && dy < owner.getBbHeight() + 2.5D
                                && spineDistance(c, owner.position(), heading(owner), 0.6D + lead.getOrDefault(r.owner, 0.0D)) < CLOSE_R;
                    }
                    if (near) { r.away = 0; continue; }
                    r.away++;
                }
                if (r.away >= 8 && r.age >= 10) {
                    r.returning = 0;
                    back.add(r.pos.asLong());
                }
            }
            if (!back.isEmpty()) {
                long[] l = new long[back.size()];
                for (int i = 0; i < l.length; i++) l[i] = back.get(i);
                BlockPos c = BlockPos.of(l[0]);
                Abilities.fx(lvl, Vec3.atCenterOf(c), 160.0D, new Packets.AbilityFx(Ability.SPATIAL_PATH.ordinal(), FX_RESTORE, -1,
                        c.getX(), c.getY(), c.getZ(), null, null, l));
                if (lvl.getRandom().nextInt(3) == 0) {
                    lvl.playSound(null, c, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 0.25F, 1.35F);
                }
            }
        }
    }

    /** The block goes home: into air or a fluid that ran in, otherwise (someone built there) it drops as an item. */
    private static void putBack(Rec r) {
        BlockState now = r.level.getBlockState(r.pos);
        if (now.isAir() || (now.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)) {
            r.level.setBlock(r.pos, r.state, FLAGS);
        } else {
            Block.dropResources(r.state, r.level, r.pos);
        }
    }

    private void restoreAll(UUID only) {
        for (Map<Long, Rec> m : lifted.values()) {
            Iterator<Rec> it = m.values().iterator();
            while (it.hasNext()) {
                Rec r = it.next();
                if (only != null && !only.equals(r.owner)) continue;
                putBack(r);
                it.remove();
                liftedCount--;
            }
        }
    }

    // ------------------------------------------------------------------ the field

    private void chime(ServerPlayer p, ServerLevel lvl, Vec3 at) {
        Integer last = lastChime.get(p.getUUID());
        if (last != null && p.tickCount - last < 4 && p.tickCount >= last) return;
        lastChime.put(p.getUUID(), p.tickCount);
        lvl.playSound(null, at.x, at.y, at.z, Sfx.CHIME.get(), SoundSource.PLAYERS, 0.35F, Sfx.p(1.6F));
        lvl.playSound(null, at.x, at.y, at.z, Sfx.GW_BLUE_VANISH.get(), SoundSource.PLAYERS, 0.6F, 1.0F);
    }

    private void hit(ServerPlayer p, ServerLevel lvl, Vec3 at) {
        Vec3 c = p.position().add(0.0D, 1.0D, 0.0D);
        Vec3 n = at.subtract(c);
        n = n.lengthSqr() < 1.0E-4D ? new Vec3(0.0D, 1.0D, 0.0D) : n.normalize();
        Vec3 rim = c.add(n.scale(SHIELD_R));
        Abilities.fx(lvl, rim, 96.0D, new Packets.AbilityFx(Ability.SPATIAL_PATH, FX_HIT, p.getId(), rim, (float) n.x, (float) n.y, (float) n.z));
        chime(p, lvl, rim);
    }

    private void deflect(ServerPlayer p, ServerLevel lvl) {
        Vec3 c = p.position().add(0.0D, 1.0D, 0.0D);
        for (Projectile pr : lvl.getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(16.0D),
                e -> e.getOwner() != p && e.getDeltaMovement().lengthSqr() > 1.0E-4D)) {
            Vec3 v = pr.getDeltaMovement(), pos = pr.position();
            Vec3 rel = pos.subtract(c);
            double dist = rel.length();
            // only what is coming in and will reach the field within a tick or two
            if (rel.dot(v) >= 0.0D) continue;
            if (dist > SHIELD_R + v.length() * 2.0D + 0.6D) continue;
            Vec3 n = dist < 1.0E-3D ? new Vec3(0.0D, 1.0D, 0.0D) : rel.scale(1.0D / dist);
            // glance off the field: reflect, lose some speed, and swing a little sideways
            Vec3 refl = v.subtract(n.scale(2.0D * v.dot(n)));
            Vec3 side = n.cross(new Vec3(0.0D, 1.0D, 0.0D));
            if (side.lengthSqr() < 1.0E-3D) side = new Vec3(1.0D, 0.0D, 0.0D);
            side = side.normalize();
            if (side.dot(v) < 0.0D) side = side.reverse();
            Vec3 out = refl.normalize().scale(0.75D).add(side.scale(0.35D)).normalize().scale(Math.max(0.3D, v.length() * 0.55D));
            pr.setPos(c.add(n.scale(SHIELD_R + 0.1D)));
            pr.setDeltaMovement(out);
            pr.hurtMarked = true;
            if (pr instanceof AbstractHurtingProjectile h) {
                h.accelerationPower = 0.035D;
            }
            hit(p, lvl, c.add(n.scale(SHIELD_R)));
        }
    }

    private void repel(ServerPlayer p, ServerLevel lvl) {
        Vec3 c = p.position().add(0.0D, 1.0D, 0.0D);
        for (EvokerFangs f : lvl.getEntitiesOfClass(EvokerFangs.class, p.getBoundingBox().inflate(4.0D),
                e -> e.isAlive() && e.getOwner() != p)) {
            if (f.position().distanceToSqr(p.position()) > 3.7D * 3.7D) continue;
            hit(p, lvl, f.position());
            f.discard();
        }
        for (LivingEntity e : lvl.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(6.2D),
                e -> e != p && e.isAlive() && !e.isSpectator() && !e.isPassengerOfSameVehicle(p))) {
            if (e instanceof Creeper cr) cr.setSwellDir(-1);
            Vec3 rel = e.getBoundingBox().getCenter().subtract(c);
            double d = rel.length();
            double reach = SHIELD_R + e.getBbWidth() * 0.5D + 0.8D;
            if (d > reach + 1.0D) continue;
            Vec3 n = new Vec3(rel.x, Math.max(0.0D, rel.y) * 0.3D, rel.z);
            n = n.lengthSqr() < 1.0E-3D ? new Vec3(1.0D, 0.0D, 0.0D) : n.normalize();
            double push = Mth.clamp((reach + 1.0D - d) * 0.12D, 0.04D, 0.32D);
            Vec3 v = e.getDeltaMovement();
            double along = v.dot(n);
            if (along < 0.0D) v = v.subtract(n.scale(along));
            v = v.add(n.scale(push));
            e.setDeltaMovement(v.x, Mth.clamp(v.y, -0.15D, 0.15D) + (e.onGround() ? 0.04D : 0.0D), v.z);
            e.hurtMarked = true;
            if (d < reach && (lvl.getGameTime() + e.getId()) % 12 == 0) hit(p, lvl, e.getBoundingBox().getCenter());
        }
    }

    /** Nothing gets through, except a warden's sonic boom and what guardians, wardens and creepers do. */
    @Override
    public boolean protects(Player p, DamageSource src) {
        if (!on.contains(p.getUUID()) || src == null) return false;
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || src.is(DamageTypes.SONIC_BOOM)) return false;
        if (pierces(src.getEntity()) || pierces(src.getDirectEntity())) return false;
        if (p instanceof ServerPlayer sp) {
            Vec3 from = src.getEntity() != null ? src.getEntity().getEyePosition()
                    : src.getSourcePosition() != null ? src.getSourcePosition() : p.position().add(0.0D, 3.0D, 0.0D);
            hit(sp, sp.level(), from);
        }
        return true;
    }

    private static boolean pierces(Entity e) {
        if (e == null) return false;
        EntityType<?> t = e.getType();
        return t == net.minecraft.world.entity.EntityTypes.GUARDIAN || t == net.minecraft.world.entity.EntityTypes.ELDER_GUARDIAN || t == net.minecraft.world.entity.EntityTypes.CREEPER || t == net.minecraft.world.entity.EntityTypes.WARDEN;
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void forget(UUID id) {
        on.remove(id);
        lastPos.remove(id);
        lead.remove(id);
        lastChime.remove(id);
        restoreAll(id);
    }

    @Override
    public void stopping(MinecraftServer server) {
        restoreAll(null);
    }

    @Override
    public void reset() {
        on.clear();
        lastPos.clear();
        lead.clear();
        lastChime.clear();
        lifted.clear();
        liftedCount = 0;
    }
}
