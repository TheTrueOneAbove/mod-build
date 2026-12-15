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
 * "Become Flarial": the caster wears The Illusioner's boss as their body (it already wears their skin) and fires his
 * attacks from a wheel, or opens his domain. Soft dependency: reflection only.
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
        boolean built;
        boolean stand; // JoJo-style: you stay visible and he floats behind you
        Form(int slot) { this.slot = slot; }
    }

    private static final Map<UUID, Form> FORMS = new HashMap<>();
    private static int nextSlot = 1;
    private static Method hits, kind, motion, damage, hurtbox, ctxBoss, attacking, fighting;
    private static java.lang.reflect.Field origin, bossAi;

    private FlarialForm() {}

    public static boolean active(Player p) { return FORMS.containsKey(p.getUUID()); }

    public static void toggle(ServerPlayer p, boolean stand) {
        Form f = FORMS.get(p.getUUID());
        if (f != null) { end(p, f); return; }
        if (!TrueOneAboveMod.isTheOne(p) && !Powers.hasAuthority(p) && !Armor.wears(p, EquipmentSlot.HEAD)) return;
        f = new Form(nextSlot++);
        f.stand = stand;
        if (!spawn(p, f, p.blockPosition())) {
            p.displayClientMessage(Component.literal("Flarial can't come: The Illusioner mod is missing"), true);
            return;
        }
        FORMS.put(p.getUUID(), f);
        p.displayClientMessage(Component.literal(stand ? "Flarial is your Stand. Tap the Flarial key for his attack wheel."
                : "You are Flarial. Tap the Flarial key for his attack wheel."), true);
    }

    /** Every attack the wheel may ask for (the packet is untrusted). */
    private static final Set<String> CASTS = Set.of("domain", "masquerade", "meteor_swarm", "ghosted_ravager", "phantom_tornado",
            "ghosted_illagers", "ghosted_phantom", "prism_bolts", "ethereal_lance_sweep", "ethereal_lance_crown",
            "everlasting_rainbow", "sun_dance", "sun_lines", "prism_dash", "prism_grid", "prism_ascension",
            "illusioner_clones", "shattered_path");
    private static final Set<String> HARD = Set.of("meteor_swarm", "ghosted_ravager", "phantom_tornado", "ghosted_illagers",
            "ghosted_phantom", "prism_bolts", "everlasting_rainbow", "sun_dance", "sun_lines", "prism_dash", "prism_grid");
    /** These reshape the floor around him, so only on his own arena disc. */
    private static final Set<String> ARENA_ONLY = Set.of("prism_ascension", "illusioner_clones", "shattered_path");

    /** Attack wheel: fire one of his attacks at what you look at (else your last prey, else the nearest mob). */
    public static void cast(ServerPlayer p, String id, boolean hard) {
        Form f = FORMS.get(p.getUUID());
        if (f == null || f.puppet == null || !CASTS.contains(id)) return;
        if (id.equals("domain")) { domain(p, f); return; }
        if (ARENA_ONLY.contains(id) && !inDomain(p)) {
            p.displayClientMessage(Component.literal("That one only works inside your domain"), true);
            return;
        }
        LivingEntity t = aimed(p, f);
        if (t == null) t = target(f, p.serverLevel());
        if (t == null) t = nearest(p, f);
        if (t == null) { p.displayClientMessage(Component.literal("No target"), true); return; }
        f.target = t.getUUID();
        try {
            if (!inDomain(p)) aiOrigin().set(f.brain, p.blockPosition());
            f.puppet.getClass().getMethod("forceAttack", String.class).invoke(f.puppet, hard && HARD.contains(id) ? id + "_hard" : id);
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().warn("Flarial cast {} failed", id, e);
        }
    }

    /** Open his domain (pulling your prey in) or, inside it, go home. */
    private static void domain(ServerPlayer p, Form f) {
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

    /** True when the attacker is this player's own puppet or one of his summons (they must never hurt their owner). */
    public static boolean ownPuppet(Player owner, Entity attacker) {
        Form f = FORMS.get(owner.getUUID());
        if (f == null || attacker == null) return false;
        // shortcut: any Illusioner ghost counts as his own while you are him, a real boss's ghosts included
        return attacker == f.puppet || (attacker.getClass().getName().startsWith(ILL) && !attacker.getClass().getName().equals(ILL + "boss.illusioner.IllusionerEntity"));
    }

    /** A hit on his body lands on you instead (unless it is your own). True when it was his body. */
    public static boolean forwardHit(LivingEntity hit, net.minecraft.world.damagesource.DamageSource src, float amount) {
        for (Map.Entry<UUID, Form> e : FORMS.entrySet()) {
            if (e.getValue().puppet != hit) continue;
            ServerPlayer owner = hit.getServer() == null ? null : hit.getServer().getPlayerList().getPlayer(e.getKey());
            Entity a = src.getEntity();
            // only blows from someone: fire, falls and the void already reach the player where they stand
            if (owner != null && a != null && a != owner && !ownPuppet(owner, a)) owner.hurt(src, amount);
            return true;
        }
        return false;
    }

    /** Selector mixins: a puppet never picks an attack by itself, only what its owner casts. */
    public static boolean puppetContext(Object ctx) {
        if (FORMS.isEmpty()) return false;
        try {
            if (ctxBoss == null) { ctxBoss = ctx.getClass().getMethod("boss"); ctxBoss.setAccessible(true); }
            Object boss = ctxBoss.invoke(ctx);
            for (Form f : FORMS.values()) if (f.puppet == boss) return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().debug("Flarial context check failed", e);
        }
        return false;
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
            if (f.puppet == null || f.puppet.isRemoved() || f.puppet.level() != p.level() || !armed(f)) {
                if (f.puppet != null) f.puppet.discard();
                if (!spawn(p, f, inDomain(p) ? origin(f) : p.blockPosition())) { end(p, f); it.remove(); continue; }
            }
            p.setInvisible(!f.stand || p.hasEffect(MobEffects.INVISIBILITY));
            follow(p, f);
            // always full: his phase changes and health-triggered attacks never fire by themselves
            if (f.puppet.getHealth() < f.puppet.getMaxHealth()) f.puppet.setHealth(f.puppet.getMaxHealth());
            if (server.getTickCount() % 10 == 0) {
                f.bar.setProgress(Math.max(0.0F, Math.min(1.0F, p.getHealth() / p.getMaxHealth())));
                for (ServerPlayer o : server.getPlayerList().getPlayers()) {
                    if (o.level() == p.level() && o.distanceToSqr(p) < 96.0D * 96.0D) f.bar.addPlayer(o);
                    else f.bar.removePlayer(o);
                }
            }
        }
    }

    /** His body is yours: it stands where you stand and looks where you look; mid-attack you ride his dashes and flights. */
    private static void follow(ServerPlayer p, Form f) {
        Mob m = f.puppet;
        if (!attacking(f)) {
            if (f.stand) { // behind your right shoulder, a little up
                double yaw = Math.toRadians(p.getYRot()), sin = Math.sin(yaw), cos = Math.cos(yaw);
                m.moveTo(p.getX() + sin * 1.3D - cos * 0.9D, p.getY() + 0.4D, p.getZ() - cos * 1.3D - sin * 0.9D, p.getYRot(), p.getXRot());
            } else m.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
            m.setYHeadRot(p.getYHeadRot());
            m.setYBodyRot(p.yBodyRot);
            m.setDeltaMovement(Vec3.ZERO);
        } else if (!f.stand && m.position().distanceToSqr(p.position()) > 0.25D) {
            p.connection.teleport(m.getX(), m.getY(), m.getZ(), p.getYRot(), p.getXRot());
            p.fallDistance = 0.0F;
        }
    }

    private static boolean attacking(Form f) {
        try {
            if (attacking == null) {
                bossAi = f.brain.getClass().getDeclaredField("bossAi");
                bossAi.setAccessible(true);
                attacking = bossAi.getType().getMethod("attacking");
                attacking.setAccessible(true);
            }
            return (boolean) attacking.invoke(bossAi.get(f.brain));
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
    }

    /** His AI drops itself if anything inside it throws; then he is rebuilt. */
    private static boolean armed(Form f) {
        try {
            if (fighting == null) fighting = f.puppet.getClass().getMethod("fighting");
            if ((boolean) fighting.invoke(f.puppet)) return true;
            LogUtils.getLogger().warn("Flarial form: his AI stopped; rebuilding him");
            return false;
        } catch (ReflectiveOperationException | LinkageError e) {
            return true;
        }
    }

    private static java.lang.reflect.Field aiOrigin() throws ReflectiveOperationException {
        if (origin == null) {
            origin = Class.forName(ILL + "boss.illusioner.IllusionerAi").getDeclaredField("arenaOrigin");
            origin.setAccessible(true);
        }
        return origin;
    }

    private static LivingEntity nearest(ServerPlayer p, Form f) {
        return p.serverLevel().getNearestEntity(LivingEntity.class,
                net.minecraft.world.entity.ai.targeting.TargetingConditions.forCombat().range(32.0D)
                        .selector(e -> e != f.puppet && !(e instanceof Player) && !e.getClass().getName().startsWith(ILL)),
                p, p.getX(), p.getY(), p.getZ(), p.getBoundingBox().inflate(32.0D));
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
            m.setPersistenceRequired();
            Object brain = Class.forName(ILL + "boss.illusioner.IllusionerAi").getConstructor(BlockPos.class).newInstance(aiOrigin);
            m.getClass().getMethod("activateAi", Class.forName(ILL + "boss.BossBrain")).invoke(m, brain);
            if (!p.serverLevel().addFreshEntity(m)) return false;
            f.puppet = m;
            f.brain = brain;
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
