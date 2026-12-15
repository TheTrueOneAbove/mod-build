package com.trueoneabove;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * "Become Flarial": the caster possesses a puppet of The Illusioner's boss (it already wears their skin) that casts
 * his whole moveset at whatever they point at, and can open his domain. Soft dependency: reflection only.
 */
public final class FlarialForm {
    private static final String ILL = "com.fqkeh.illusioner.";
    private static final double RANGE = 64.0D;

    private static final class Form {
        final int slot;
        final ServerBossEvent bar = new ServerBossEvent(Component.literal("Flarial"),
                BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        Mob puppet;
        Object brain;
        UUID target;
        ResourceKey<Level> homeDim;
        Vec3 home;
        Vec3 last;
        boolean built;
        Form(int slot) { this.slot = slot; }
    }

    private static final Map<UUID, Form> FORMS = new HashMap<>();
    private static int nextSlot = 1;
    private static Method hits, kind, motion, damage, hurtbox;

    private FlarialForm() {}

    public static boolean active(ServerPlayer p) { return FORMS.containsKey(p.getUUID()); }

    public static void toggle(ServerPlayer p) {
        Form f = FORMS.get(p.getUUID());
        if (f != null) { end(p, f); return; }
        if (!TrueOneAboveMod.isTheOne(p) && !Powers.hasAuthority(p) && !Armor.wears(p, EquipmentSlot.HEAD)) return;
        f = new Form(nextSlot++);
        if (!spawn(p, f, p.blockPosition())) {
            p.displayClientMessage(Component.literal("Flarial can't come: The Illusioner mod is missing"), true);
            return;
        }
        FORMS.put(p.getUUID(), f);
        p.displayClientMessage(Component.literal("You are Flarial. Point + Flarial key: hunt it. At nothing: his domain."), true);
    }

    /** Flarial key while transformed: lock onto what you point at, else open (or leave) the domain. */
    public static void act(ServerPlayer p) {
        Form f = FORMS.get(p.getUUID());
        if (f == null) return;
        LivingEntity hit = aimed(p, f);
        if (hit != null) {
            f.target = hit.getUUID();
            p.displayClientMessage(Component.literal("Flarial hunts ").append(hit.getDisplayName()), true);
            return;
        }
        if (inDomain(p)) { goHome(p, f); return; }
        ServerLevel voidLevel = p.server.getLevel(ModDims.key());
        if (voidLevel == null) return;
        BlockPos o = origin(f);
        try {
            if (!f.built) {
                Class.forName(ILL + "world.ArenaBuilder").getMethod("buildFull", ServerLevel.class, BlockPos.class)
                        .invoke(null, voidLevel, o);
                f.built = true;
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().warn("Flarial domain: The Illusioner is a different version", e);
            return;
        }
        f.homeDim = p.level().dimension();
        f.home = p.position();
        LivingEntity t = target(f, p.serverLevel());
        p.teleportTo(voidLevel, o.getX() + 0.5D, o.getY(), o.getZ() - 8.5D, 0.0F, 0.0F);
        if (t != null) move(t, voidLevel, new Vec3(o.getX() + 0.5D, o.getY(), o.getZ() + 8.5D));
        f.last = null;
    }

    /** The puppet's attack targets (for the IllusionerAi mixin): null for a real boss, else his locked prey or none. */
    public static List<LivingEntity> targets(Object brain) {
        for (Form f : FORMS.values()) {
            if (f.brain != brain) continue;
            LivingEntity t = f.puppet == null ? null : target(f, (ServerLevel) f.puppet.level());
            return t == null ? List.of() : List.of(t);
        }
        return null;
    }

    public static boolean anyActive() { return !FORMS.isEmpty(); }

    /** True when the attacker is this player's own puppet (it must never hurt its owner). */
    public static boolean ownPuppet(Player owner, Entity attacker) {
        Form f = FORMS.get(owner.getUUID());
        return f != null && attacker != null && attacker == f.puppet;
    }

    /** His prism volleys only check players; repeat the same hit test for a locked non-player target. */
    public static void prismHit(ServerLevel level, Object volley, LivingEntity boss, float partial) {
        for (Form f : FORMS.values()) {
            if (f.puppet != boss) continue;
            LivingEntity t = target(f, level);
            if (t == null || t instanceof Player || t.invulnerableTime > 0) return;
            try {
                if (hits == null) {
                    Class<?> v = Class.forName(ILL + "boss.illusioner.prism.PrismVolley");
                    Class<?> k = Class.forName(ILL + "boss.illusioner.prism.PrismKind");
                    Class<?> m = Class.forName(ILL + "boss.illusioner.prism.PrismMotion");
                    kind = v.getMethod("kind"); damage = v.getMethod("damage"); motion = k.getMethod("motion");
                    hits = m.getMethod("hits", v, float.class, AABB.class);
                    hurtbox = Class.forName(ILL + "boss.BossDamage").getMethod("hurtbox", Entity.class);
                    for (Method x : new Method[]{kind, damage, motion, hits, hurtbox}) x.setAccessible(true);
                }
                Object mo = motion.invoke(kind.invoke(volley));
                if ((boolean) hits.invoke(mo, volley, partial, hurtbox.invoke(null, t)))
                    t.hurt(level.damageSources().indirectMagic(boss, boss), (float) damage.invoke(volley));
            } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
                LogUtils.getLogger().debug("Flarial prism hit failed", e);
            }
            return;
        }
    }

    public static void tick(MinecraftServer server) {
        if (FORMS.isEmpty()) return;
        Iterator<Map.Entry<UUID, Form>> it = FORMS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Form> e = it.next();
            Form f = e.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null || !p.isAlive()) { // logged out or died
                drop(f);
                if (p != null) p.setInvisible(false);
                it.remove();
                continue;
            }
            if (f.puppet == null || f.puppet.isRemoved() || f.puppet.level() != p.level()) {
                if (f.puppet != null) f.puppet.discard();
                if (!spawn(p, f, inDomain(p) ? origin(f) : p.blockPosition())) { end(p, f); it.remove(); continue; }
            }
            p.setInvisible(true);
            follow(p, f);
            if (server.getTickCount() % 10 == 0) {
                // full health outside his domain keeps the block-placing platform run (below 75%) out of the overworld
                f.puppet.setHealth(f.puppet.getMaxHealth() * (inDomain(p) ? 0.45F : 1.0F));
                f.bar.setProgress(Math.max(0.0F, Math.min(1.0F, p.getHealth() / p.getMaxHealth())));
                for (ServerPlayer o : server.getPlayerList().getPlayers()) {
                    if (o.level() == p.level() && o.distanceToSqr(p) < 96.0D * 96.0D) f.bar.addPlayer(o);
                    else f.bar.removePlayer(o);
                }
            }
        }
    }

    /** Player walking: he follows. Player still: they ride his dashes and flights. */
    private static void follow(ServerPlayer p, Form f) {
        Vec3 now = p.position();
        Mob m = f.puppet;
        if (f.last == null || now.distanceToSqr(f.last) > 0.0025D) {
            m.moveTo(now.x, now.y, now.z, p.getYRot(), 0.0F);
            m.setDeltaMovement(Vec3.ZERO);
        } else if (m.position().distanceToSqr(now) > 0.25D) {
            p.connection.teleport(m.getX(), m.getY(), m.getZ(), p.getYRot(), p.getXRot());
            p.fallDistance = 0.0F;
        }
        f.last = p.position();
    }

    private static void end(ServerPlayer p, Form f) {
        if (inDomain(p)) goHome(p, f);
        drop(f);
        p.setInvisible(p.hasEffect(MobEffects.INVISIBILITY));
        FORMS.remove(p.getUUID());
        p.displayClientMessage(Component.literal("Flarial fades"), true);
    }

    private static void drop(Form f) {
        if (f.puppet != null) f.puppet.discard();
        f.puppet = null;
        f.brain = null;
        f.bar.removeAllPlayers();
    }

    private static boolean spawn(ServerPlayer p, Form f, BlockPos aiOrigin) {
        try {
            EntityType<?> type = (EntityType<?>) Class.forName(ILL + "entity.ModEntities").getField("ILLUSIONER").get(null);
            Entity e = type.create(p.serverLevel());
            if (!(e instanceof Mob m)) return false;
            m.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0.0F);
            m.setInvulnerable(true);
            m.setPersistenceRequired();
            Object brain = Class.forName(ILL + "boss.illusioner.IllusionerAi").getConstructor(BlockPos.class).newInstance(aiOrigin);
            m.getClass().getMethod("activateAi", Class.forName(ILL + "boss.BossBrain")).invoke(m, brain);
            if (!p.serverLevel().addFreshEntity(m)) return false;
            f.puppet = m;
            f.brain = brain;
            f.last = null;
            return true;
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            LogUtils.getLogger().warn("Flarial form: The Illusioner is missing or a different version", e);
            return false;
        }
    }

    private static void goHome(ServerPlayer p, Form f) {
        ServerLevel home = f.homeDim == null ? null : p.server.getLevel(f.homeDim);
        if (home == null) home = p.server.overworld();
        Vec3 at = f.home != null ? f.home : Vec3.atBottomCenterOf(home.getSharedSpawnPos());
        LivingEntity t = target(f, p.serverLevel());
        p.teleportTo(home, at.x, at.y, at.z, p.getYRot(), p.getXRot());
        if (t != null) move(t, home, at.add(3.0D, 0.0D, 0.0D));
        f.last = null;
    }

    private static void move(LivingEntity t, ServerLevel to, Vec3 at) {
        if (t instanceof ServerPlayer sp) sp.teleportTo(to, at.x, at.y, at.z, sp.getYRot(), sp.getXRot());
        else t.teleportTo(to, at.x, at.y, at.z, Set.of(), t.getYRot(), t.getXRot());
    }

    private static LivingEntity target(Form f, ServerLevel level) {
        if (f.target == null) return null;
        return level.getEntity(f.target) instanceof LivingEntity t && t.isAlive() && !t.isSpectator() ? t : null;
    }

    private static boolean inDomain(ServerPlayer p) { return p.level().dimension() == ModDims.key(); }

    private static BlockPos origin(Form f) { return ModDims.origin().offset(4000 * f.slot, 0, 0); }

    /** The living thing under the crosshair (not you or your puppet). */
    private static LivingEntity aimed(ServerPlayer p, Form f) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(RANGE));
        HitResult block = p.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p.level(), p, eye, end, new AABB(eye, end).inflate(1.0D),
                e -> e instanceof LivingEntity && e.isAlive() && e != f.puppet && !e.isSpectator(), 0.3F);
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    /** The Illusioner's arena dimension and origin, read once. */
    private static final class ModDims {
        private static ResourceKey<Level> key;
        private static BlockPos origin;

        @SuppressWarnings("unchecked")
        static ResourceKey<Level> key() {
            if (key == null) {
                try {
                    Class<?> c = Class.forName(ILL + "world.ModDimensions");
                    key = (ResourceKey<Level>) c.getField("CORRUPTED_VOID").get(null);
                    origin = (BlockPos) c.getField("ARENA_ORIGIN").get(null);
                } catch (ReflectiveOperationException | LinkageError e) {
                    return null;
                }
            }
            return key;
        }

        static BlockPos origin() { key(); return origin == null ? BlockPos.ZERO : origin; }
    }
}
