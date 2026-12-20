package com.trueoneabove;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Gate of Babylon (Alt three times in Atlas armor). Fifty seconds: the caster rises into the sky, a wall of
 * golden gates opens behind them, and an endless barrage of weapons pours out of it onto their opponent, ending
 * with one colossal sword. The server owns everything that matters (hovering, invulnerability, who gets hit and
 * how hard); clients get the start, the target and the end, and draw the rest themselves.
 */
public final class Gate {
    private Gate() {}

    /**
     * Timeline, in ticks from the cast. The client's visuals follow the same marks. After the barrage the swords
     * swirl for five seconds round where the last sword will hang before it forms, so the strike is at 906.
     * From SURGE to ALL_AT_ONCE the barrage comes in waves, one every SURGE_WAVE ticks, each with a bell.
     */
    public static final int FIRE_START = 150, SURGE = 470, SURGE_WAVE = 64, ALL_AT_ONCE = 726, FINALE = 776, FINALE_HIT = 906;
    /** Fifty seconds (and however long it waits for its caster's word): the strike, the ring, a slow way home. */
    public static final int DURATION = FINALE_HIT + 96;
    /**
     * When the spot the last sword will strike is fixed (and sent to everyone): the swords start to gather there.
     * Before the camera goes under the swirl, so every shot of it is framed on the real spot.
     */
    public static final int FINALE_POINT = 716;
    /**
     * The Gate holds here, every gate open and every blade loaded, until its caster right-clicks (or presses Alt)
     * to unleash it, or gateWaitTicks run out. The story clock stands still meanwhile.
     */
    public static final int WAIT_AT = FIRE_START - 1;
    /** waitMax for a Gate that waits until its caster lets the swords go, however long that takes. */
    public static final int FOREVER = 1_000_000_000;
    /** How far from where the last sword strikes everything else is hit too. */
    private static final double BLAST = 16.0D;
    /** What the last sword does to the opponent (the swords before it do nothing but hold them). */
    private static final float TARGET_DAMAGE = 1500.0F;
    /** How far the Gate looks for an opponent. */
    private static final double RANGE = 48.0D;
    /** The rain of small swords: how far round the opponent it reaches others, how many at once, and each hit. */
    private static final double RAIN_REACH = 28.0D;
    private static final int RAIN_VICTIMS = 12;
    private static final float RAIN_DAMAGE = 4.0F;

    public static final ResourceKey<DamageType> DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(TrueOneAboveMod.MODID, "gate_of_babylon"));

    private static final class Active {
        final UUID caster;
        final ServerLevel level;
        final long seed;
        int age;
        LivingEntity target;
        Vec3 aim;
        boolean wasMayfly, wasFlying;
        int sentTargetId = Integer.MIN_VALUE;
        /** Where the last sword strikes (the ground under the opponent), and whether it leaves a crater there. */
        Vec3 finale;
        boolean crater;
        Vec3 origin;
        /** Ticks since the cast (never stops), and the wait for the caster's word. */
        int clock, held, waitMax;
        boolean holding, released;
        /** The opponent is held where they stand from the cast until the last sword strikes. */
        LivingEntity pinned;
        Vec3 pinAt;
        /** Everything else near the opponent: the rain of swords hits these (the opponent only feels the giant ones). */
        final List<LivingEntity> victims = new java.util.ArrayList<>();
        int[] sentVictims = new int[0];

        Active(UUID caster, ServerLevel level, long seed) {
            this.caster = caster; this.level = level; this.seed = seed;
        }
    }

    /** A flanking sword's strike, a little after the main one. */
    private record Flank(ServerLevel level, UUID caster, double x, double z, long due, long seed) {}

    private static final java.util.List<Flank> FLANKS = new java.util.ArrayList<>();
    /**
     * After the main strike two flanking giant swords come down, one each side of it: how many, the ticks after the
     * main strike the first lands, the ticks between them, and how far to each side they land.
     */
    public static final int RING = 2, FLANK_FIRST = 25, FLANK_STEP = 25;
    public static final double FLANK_SIDE = 90.0D;
    /** Ticks after the main strike that flanking sword k (0: left, 1: right) lands. */
    public static int flankDelay(int k) { return FLANK_FIRST + k * FLANK_STEP; }
    public static final int FLANK_LAST = FLANK_FIRST + (RING - 1) * FLANK_STEP;

    private static final Map<UUID, Active> ACTIVE = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    public static boolean isActive(UUID id) { return ACTIVE.containsKey(id); }

    private static void sound(ServerLevel level, Vec3 p, SoundEvent e, float vol, float pitch) {
        level.playSound(null, p.x, p.y, p.z, e, SoundSource.PLAYERS, vol, pitch);
    }

    private static PacketDistributor.PacketTarget near(Active a, Vec3 p) {
        return PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(p.x, p.y, p.z, 256.0D, a.level.dimension()));
    }

    // ------------------------------------------------------------------ opening

    /** Saved with the player (kept through death): the one Gate opened without Flatlas armor has been spent. */
    private static final String USED = "trueoneabove_gate_used";

    /** Wearing any piece of Flatlas armor: the Gate opens as often as you like. */
    public static boolean wearsFlatlas(Player p) {
        for (EquipmentSlot s : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (p.getItemBySlot(s).getItem() instanceof JayRSkyArmorItem a && a.both) return true;
        }
        return false;
    }

    public static boolean spent(Player p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(USED);
    }

    public static void setSpent(Player p, boolean v) {
        net.minecraft.nbt.CompoundTag keep = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (v) keep.putBoolean(USED, true); else keep.remove(USED);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, keep);
    }

    public static void cast(ServerPlayer sp) {
        if (ACTIVE.containsKey(sp.getUUID())) return;
        if (Armor.atlasPieces(sp) <= 0) return;
        // once only; with Flatlas armor on, without end
        boolean free = wearsFlatlas(sp);
        if (!free && spent(sp)) {
            sp.displayClientMessage(Component.literal("§6§oThe Gate opens only once. Wear Flatlas armor to open it again."), true);
            return;
        }
        long now = sp.server.getTickCount();
        Long last = COOLDOWN.get(sp.getUUID());
        if (last != null && now >= last && now - last < 200) {
            sp.displayClientMessage(Component.literal("§6§oThe Gate is still closing..."), true);
            return;
        }
        Active a = new Active(sp.getUUID(), sp.serverLevel(), sp.getRandom().nextLong());
        a.wasMayfly = sp.getAbilities().mayfly;
        a.wasFlying = sp.getAbilities().flying;
        sp.getAbilities().mayfly = true;
        sp.getAbilities().flying = true;
        sp.onUpdateAbilities();
        a.origin = sp.position();
        a.waitMax = TOAServerConfig.GATE_WAIT_FOREVER.get() ? FOREVER : TOAServerConfig.GATE_WAIT.get();
        a.target = pick(sp, null, true);
        a.aim = aimOf(a, sp);
        ACTIVE.put(sp.getUUID(), a);
        if (!free) setSpent(sp, true);

        Vec3 o = sp.position();
        Vec3 d = a.aim.subtract(o);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        if (d.x * d.x + d.z * d.z < 1.0E-4D) yaw = sp.getYRot();
        int tid = a.target == null ? -1 : a.target.getId();
        a.sentTargetId = tid;
        TrueOneAboveMod.PACKET_HANDLER.send(near(a, o),
                new Packets.GateStart(sp.getUUID(), sp.getId(), a.seed, o.x, o.y, o.z, yaw, tid, a.aim.x, a.aim.y, a.aim.z, a.waitMax));
        sound(a.level, o, SoundEvents.BEACON_ACTIVATE, 2.0F, 0.7F);
        sound(a.level, o, SoundEvents.BELL_RESONATE, 2.0F, 0.6F);
    }

    // ------------------------------------------------------------------ choosing the opponent

    private static boolean valid(LivingEntity e, ServerPlayer sp) {
        if (e == null || e == sp || !e.isAlive() || e.isRemoved() || e.isSpectator() || e.level() != sp.level()) return false;
        if (e instanceof ArmorStand) return false;
        if (e instanceof Player p && (p.isCreative() || TrueOneAboveMod.isTheOne(p))) return false;
        if (e instanceof TamableAnimal t && sp.getUUID().equals(t.getOwnerUUID())) return false;
        return e.distanceToSqr(sp) < (RANGE + 24.0D) * (RANGE + 24.0D);
    }

    /**
     * Who the Gate fires at: whatever just hurt the caster; else, at the cast, whatever they're looking at; else the
     * nearest monster or player within 48 blocks; else the nearest living thing at all.
     */
    private static LivingEntity pick(ServerPlayer sp, LivingEntity current, boolean fromLook) {
        LivingEntity hurtBy = sp.getLastHurtByMob();
        if (valid(hurtBy, sp)) return hurtBy;
        if (fromLook) {
            Vec3 eye = sp.getEyePosition(), look = sp.getLookAngle();
            Vec3 end = eye.add(look.scale(64.0D));
            EntityHitResult hit = ProjectileUtil.getEntityHitResult(sp, eye, end,
                    sp.getBoundingBox().expandTowards(look.scale(64.0D)).inflate(2.0D),
                    e -> e instanceof LivingEntity le && valid(le, sp), 64.0D * 64.0D);
            if (hit != null && hit.getEntity() instanceof LivingEntity le) return le;
        }
        if (valid(current, sp)) return current;
        List<LivingEntity> around = sp.serverLevel().getEntitiesOfClass(LivingEntity.class,
                sp.getBoundingBox().inflate(RANGE, RANGE + 24.0D, RANGE), e -> valid(e, sp));
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : around) {
            double score = e.distanceToSqr(sp) * ((e instanceof Enemy || e instanceof Player) ? 1.0D : 6.0D);
            if (score < bestScore) { bestScore = score; best = e; }
        }
        return best;
    }

    /** Where the weapons go: the target's body, or with no target, wherever the caster was looking. */
    private static Vec3 aimOf(Active a, ServerPlayer sp) {
        if (a.target != null) return a.target.getBoundingBox().getCenter();
        if (a.aim != null) return a.aim;
        Vec3 eye = sp.getEyePosition(), look = sp.getLookAngle();
        var hit = sp.level().clip(new ClipContext(eye, eye.add(look.scale(64.0D)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
        return hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(30.0D)) : hit.getLocation();
    }

    // ------------------------------------------------------------------ the barrage

    private static DamageSource source(ServerPlayer sp) {
        return new DamageSource(sp.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), null, sp);
    }

    /** One hit, through the usual half-second of invulnerability. */
    private static void strike(LivingEntity e, ServerPlayer sp, float dmg) {
        Vec3 v = e.getDeltaMovement();
        e.invulnerableTime = 0;
        e.hurt(source(sp), dmg);
        e.setDeltaMovement(v.x * 0.2D, Math.min(v.y, 0.0D) - 0.04D, v.z * 0.2D);
        if (e instanceof ServerPlayer) e.hurtMarked = true;
    }

    // ------------------------------------------------------------------ holding the opponent

    /**
     * The opponent can't move while the Gate is open: no walking, jumping, flying or swimming away. They take no
     * damage until the last sword strikes; the rain of swords only nails them where they stand.
     */
    private static void pin(Active a, ServerPlayer sp) {
        LivingEntity t = a.target != null && valid(a.target, sp) ? a.target : null;
        if (t != a.pinned) {
            unpin(a);
            a.pinned = t;
            a.pinAt = t == null ? null : t.position();
        }
        if (t == null) return;
        Vec3 at = a.pinAt;
        t.setDeltaMovement(Vec3.ZERO);
        t.fallDistance = 0.0F;
        if (t.position().distanceToSqr(at) > 1.0E-4D) {
            if (t instanceof ServerPlayer p) p.connection.teleport(at.x, at.y, at.z, p.getYRot(), p.getXRot());
            else t.setPos(at.x, at.y, at.z);
        }
        t.hurtMarked = true;
        if (t instanceof net.minecraft.world.entity.Mob m) m.getNavigation().stop();
        if (a.clock % 10 == 0 && t instanceof ServerPlayer) {
            // players predict their own movement: slowed to nothing, and a jump boost so negative they can't jump
            // (mobs are simply put back every tick; on a mob that amplifier would be a huge jump boost instead)
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 9, false, false, false));
            t.addEffect(new MobEffectInstance(MobEffects.JUMP, 30, 250, false, false, false));
        }
    }

    private static void unpin(Active a) {
        if (a.pinned == null) return;
        a.pinned.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        a.pinned.removeEffect(MobEffects.JUMP);
        a.pinned = null;
        a.pinAt = null;
    }

    // ------------------------------------------------------------------ the wait for the caster's word

    /** Right-click (or Alt) from the caster while the Gate waits: the swords fly, at whatever they're looking at. */
    public static void command(ServerPlayer sp) {
        Active a = ACTIVE.get(sp.getUUID());
        if (a == null || !a.holding) return;
        release(a, sp, true);
    }

    private static void release(Active a, ServerPlayer sp, boolean aimed) {
        a.holding = false;
        a.released = true;
        if (aimed) {
            Vec3 eye = sp.getEyePosition(), look = sp.getLookAngle();
            EntityHitResult hit = ProjectileUtil.getEntityHitResult(sp, eye, eye.add(look.scale(80.0D)),
                    sp.getBoundingBox().expandTowards(look.scale(80.0D)).inflate(2.0D),
                    e -> e instanceof LivingEntity le && valid(le, sp), 80.0D * 80.0D);
            if (hit != null && hit.getEntity() instanceof LivingEntity le) {
                a.target = le;
                a.aim = le.getBoundingBox().getCenter();
            }
        }
        sendTarget(a, sp);
        TrueOneAboveMod.PACKET_HANDLER.send(near(a, sp.position()), new Packets.GateGo(a.caster));
        sound(a.level, sp.position(), SoundEvents.TRIDENT_THUNDER, 2.5F, 0.8F);
        sound(a.level, sp.position(), SoundEvents.BELL_RESONATE, 2.5F, 0.5F);
    }

    private static void sendTarget(Active a, ServerPlayer sp) {
        int tid = a.target == null ? -1 : a.target.getId();
        a.sentTargetId = tid;
        TrueOneAboveMod.PACKET_HANDLER.send(near(a, sp.position()), new Packets.GateTarget(a.caster, tid, a.aim.x, a.aim.y, a.aim.z));
    }

    /** Who else the rain of small swords is hitting: the nearest living things round the opponent, never the opponent. */
    private static void findVictims(Active a, ServerPlayer sp) {
        a.victims.clear();
        if (a.aim != null) {
            Vec3 c = a.aim;
            List<LivingEntity> around = new java.util.ArrayList<>(a.level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(c, c).inflate(RAIN_REACH, 20.0D, RAIN_REACH), e -> e != a.target && valid(e, sp)));
            around.sort((x, y) -> Double.compare(x.distanceToSqr(c), y.distanceToSqr(c)));
            for (int i = 0; i < around.size() && i < RAIN_VICTIMS; i++) a.victims.add(around.get(i));
        }
        int[] ids = new int[a.victims.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = a.victims.get(i).getId();
        if (java.util.Arrays.equals(ids, a.sentVictims) && a.clock % 40 != 0) return;
        a.sentVictims = ids;
        TrueOneAboveMod.PACKET_HANDLER.send(near(a, sp.position()), new Packets.GateVictims(a.caster, ids));
    }

    /**
     * The rain of small swords hurts everything else round the opponent, harder as it thickens and hardest when every
     * gate fires at once. The opponent is never hurt by it: only the giant swords touch them.
     */
    private static void rain(Active a, ServerPlayer sp) {
        if (a.victims.isEmpty()) return;
        int every = a.age >= ALL_AT_ONCE ? 3 : a.age >= SURGE ? ((a.age - SURGE) % SURGE_WAVE < 20 ? 3 : 6)
                : a.age < FIRE_START + 70 ? 12 : 7;
        for (LivingEntity e : a.victims) {
            if (e == a.target || !valid(e, sp)) continue;
            if ((a.age + e.getId()) % every != 0) continue;
            strike(e, sp, RAIN_DAMAGE);
        }
    }

    /** The rain of swords leaves small pits in the ground around the opponent (if they are on the ground). */
    private static void rainPit(Active a, ServerPlayer sp) {
        if (!TOAServerConfig.GATE_CRATER.get() || a.aim == null) return;
        var rnd = a.level.random;
        double th = rnd.nextDouble() * Math.PI * 2.0D, r = 2.0D + 10.0D * Math.sqrt(rnd.nextDouble());
        int x = Mth.floor(a.aim.x + Math.cos(th) * r), z = Mth.floor(a.aim.z + Math.sin(th) * r);
        if (!a.level.hasChunk(x >> 4, z >> 4)) return;
        int gy = a.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(gy - a.aim.y) > 6.0D) return;
        Crater.pit(a.level, x, z, 1 + rnd.nextInt(2), rnd);
    }

    /**
     * Fixes where the last sword comes down: the ground under the opponent (a cave floor if they're in a cave),
     * or straight below them if they're flying. Over water it still strikes, but leaves no crater.
     */
    private static void fixFinale(Active a, ServerPlayer sp) {
        Vec3 c = a.target != null && valid(a.target, sp) ? a.target.position() : a.aim;
        int x = Mth.floor(c.x), z = Mth.floor(c.z), from = Mth.floor(c.y + 0.5D);
        double gy = Double.NaN;
        boolean wet = false;
        if (a.level.hasChunk(x >> 4, z >> 4)) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int y = from; y >= Math.max(a.level.getMinBuildHeight() + 1, from - 14); y--) {
                BlockState st = a.level.getBlockState(p.set(x, y - 1, z));
                if (!st.getFluidState().isEmpty()) { wet = true; break; }
                if (st.blocksMotion()) { gy = y; break; }
            }
            if (Double.isNaN(gy)) {
                int h = a.level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                if (h > a.level.getMinBuildHeight() + 1 && h <= from) gy = h;
            }
        }
        a.crater = !Double.isNaN(gy) && !wet && TOAServerConfig.GATE_CRATER.get();
        a.finale = new Vec3(c.x, Double.isNaN(gy) ? c.y : gy, c.z);
        TrueOneAboveMod.PACKET_HANDLER.send(near(a, a.finale), new Packets.GateFinale(a.caster, a.finale.x, a.finale.y, a.finale.z,
                a.crater ? Crater.BIG : 0, a.crater ? Crater.depthFor(Crater.BIG) : 0));
    }

    private static void finale(Active a, ServerPlayer sp) {
        Vec3 c = a.finale != null ? a.finale : a.aim;
        double reach = BLAST;
        // the only damage the Gate does: everything it held back lands at once
        unpin(a);
        if (a.target != null && valid(a.target, sp)) strike(a.target, sp, TARGET_DAMAGE);
        for (LivingEntity e : a.level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(reach, reach + 6.0D, reach),
                e -> e != a.target && valid(e, sp))) {
            strike(e, sp, 150.0F);
            Vec3 away = e.position().subtract(c);
            if (away.lengthSqr() > 1.0E-4D) {
                Vec3 push = away.normalize().scale(1.4D);
                e.setDeltaMovement(push.x, 0.6D, push.z);
                e.hurtMarked = true;
            }
        }
        sound(a.level, c, SoundEvents.GENERIC_EXPLODE, 4.0F, 0.6F);
        sound(a.level, c, SoundEvents.LIGHTNING_BOLT_THUNDER, 4.0F, 0.8F);
        sound(a.level, c, SoundEvents.WARDEN_SONIC_BOOM, 3.0F, 0.7F);
        if (a.crater && a.finale != null) {
            int x = Mth.floor(c.x), y = Mth.floor(c.y), z = Mth.floor(c.z);
            Crater.fling(a.level, c.x, c.z, 6.0D, Crater.BIG + 14.0D, Platform.ANDROID ? 18 : 60, a.seed);
            Crater.start(a.level, x, y, z, a.seed, Crater.BIG);
            if (TOAServerConfig.GATE_RIFT.get()) {
                Vec3 o = a.origin != null ? a.origin : sp.position();
                Crater.rift(a.level, o.x, o.z, x, y, z, Crater.RIFT_LENGTH, a.seed);
            }
        }
        if (a.finale != null && a.origin != null) {
            long now = a.level.getServer().getTickCount();
            for (int k = 0; k < RING; k++) {
                double[] p = flankPoint(a.origin, a.finale, k);
                FLANKS.add(new Flank(a.level, a.caster, p[0], p[1], now + flankDelay(k), a.seed + k + 1));
            }
        }
    }

    /** Where flanking sword k (0: left, 1: right) lands: beside the main strike, across the line from the caster to it. */
    public static double[] flankPoint(Vec3 origin, Vec3 strike, int k) {
        double dx = strike.x - origin.x, dz = strike.z - origin.z, d = Math.hypot(dx, dz);
        if (d < 1.0E-6D) { dx = 0.0D; dz = 1.0D; d = 1.0D; }
        double side = k == 0 ? -FLANK_SIDE : FLANK_SIDE;
        return new double[]{strike.x - dz / d * side, strike.z + dx / d * side};
    }

    private static void flanks(MinecraftServer server) {
        long now = server.getTickCount();
        for (Iterator<Flank> it = FLANKS.iterator(); it.hasNext(); ) {
            Flank f = it.next();
            if (f.due() > now) continue;
            it.remove();
            int x = Mth.floor(f.x()), z = Mth.floor(f.z());
            if (!f.level().hasChunk(x >> 4, z >> 4)) continue;
            int y = f.level().getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
            Vec3 c = new Vec3(f.x(), y, f.z());
            ServerPlayer sp = server.getPlayerList().getPlayer(f.caster());
            if (sp != null && sp.serverLevel() == f.level()) {
                for (LivingEntity e : f.level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(12.0D, 18.0D, 12.0D), e -> valid(e, sp))) {
                    strike(e, sp, 100.0F);
                    Vec3 away = e.position().subtract(c);
                    if (away.lengthSqr() > 1.0E-4D) {
                        Vec3 push = away.normalize().scale(1.2D);
                        e.setDeltaMovement(push.x, 0.5D, push.z);
                        e.hurtMarked = true;
                    }
                }
            }
            f.level().playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3.0F, 0.7F);
            f.level().playSound(null, c.x, c.y, c.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 3.0F, 0.9F);
            if (TOAServerConfig.GATE_CRATER.get()
                    && f.level().getFluidState(new BlockPos(x, y, z)).isEmpty() && f.level().getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) {
                Crater.fling(f.level(), f.x(), f.z(), 4.0D, Crater.FLANK + 8.0D, Platform.ANDROID ? 8 : 28, f.seed());
                Crater.start(f.level(), x, y, z, f.seed(), Crater.FLANK);
            }
        }
    }

    // ------------------------------------------------------------------ every tick

    public static void tick(MinecraftServer server) {
        if (!FLANKS.isEmpty()) flanks(server);
        if (ACTIVE.isEmpty()) return;
        Iterator<Active> it = ACTIVE.values().iterator();
        while (it.hasNext()) {
            Active a = it.next();
            a.clock++;
            if (a.holding) {
                a.held++;
            } else {
                a.age++;
                if (a.age == WAIT_AT && a.waitMax > 0 && !a.released) { a.holding = true; a.held = 0; }
            }
            ServerPlayer sp = server.getPlayerList().getPlayer(a.caster);
            if (a.age >= DURATION || sp == null || !sp.isAlive() || sp.serverLevel() != a.level) {
                end(a, sp, server);
                it.remove();
                continue;
            }
            // hovering in the sky for the whole Gate
            sp.fallDistance = 0.0F;
            if (!sp.getAbilities().mayfly || !sp.getAbilities().flying) {
                sp.getAbilities().mayfly = true;
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
            }
            if (a.holding && a.held >= a.waitMax) release(a, sp, false);
            if (a.age < FINALE_HIT) pin(a, sp);
            if (a.clock % 5 == 0) {
                if (!valid(a.target, sp)) a.target = pick(sp, a.target, false);
                if (a.target != null) a.aim = a.target.getBoundingBox().getCenter();
                sendTarget(a, sp);
                findVictims(a, sp);
            }
            if (a.holding) continue;
            if (a.age >= FIRE_START + 10 && a.age < FINALE) rain(a, sp);
            if (a.age >= FIRE_START + 10 && a.age < FINALE && a.age % (Platform.ANDROID ? 5 : 3) == 0) rainPit(a, sp);
            if (a.age == FINALE_POINT) fixFinale(a, sp);
            if (a.age == FINALE_HIT) finale(a, sp);
            if (a.age >= SURGE && a.age < ALL_AT_ONCE && (a.age - SURGE) % SURGE_WAVE == 0)
                sound(a.level, sp.position(), SoundEvents.BELL_RESONATE, 2.0F, 0.7F);
            if (a.age == ALL_AT_ONCE) sound(a.level, sp.position(), SoundEvents.BELL_RESONATE, 3.0F, 0.5F);
        }
    }

    private static void end(Active a, ServerPlayer sp, MinecraftServer server) {
        unpin(a);
        if (sp != null) {
            if (!sp.isCreative() && !sp.isSpectator()) {
                sp.getAbilities().mayfly = a.wasMayfly;
                sp.getAbilities().flying = a.wasFlying && a.wasMayfly;
                sp.onUpdateAbilities();
            }
            sp.fallDistance = 0.0F;
            sp.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 240, 0, false, false));
            sound(a.level, sp.position(), SoundEvents.BEACON_DEACTIVATE, 2.0F, 1.2F);
        }
        COOLDOWN.put(a.caster, (long) server.getTickCount());
        Vec3 p = sp != null ? sp.position() : a.aim;
        TrueOneAboveMod.PACKET_HANDLER.send(near(a, p), new Packets.GateEnd(a.caster));
    }

    public static void forget(UUID id) { COOLDOWN.remove(id); }

    public static void reset() {
        for (Active a : ACTIVE.values()) unpin(a);
        FLANKS.clear();
        ACTIVE.clear();
        COOLDOWN.clear();
    }

    /** For the "who's this entity" checks elsewhere (e.g. invulnerability). */
    public static boolean isCasting(Entity e) { return e instanceof Player p && ACTIVE.containsKey(p.getUUID()); }
}
