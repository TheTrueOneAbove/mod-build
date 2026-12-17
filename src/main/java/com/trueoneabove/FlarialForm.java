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
        final ServerBossEvent bar = new ServerBossEvent(Component.literal("Flarial"),
                BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        Mob puppet;
        Object brain;
        UUID target;
        ResourceKey<Level> homeDim;
        Vec3 home;
        Object enc; // his real encounter (cinematic, mirror floor, voice, music) while the domain is open
        UUID pull; // a non-player prey to bring in once the fight begins
        boolean stand; // JoJo-style: you stay visible and he floats behind you
        boolean adopted; // puppet is the encounter's own boss, not ours
        Entity dummy; // stand-in prey so a move plays out with nothing to aim at
        long dummyAt, lastCast, lastPunch;
        int punch, combo; boolean left; // stand M1: lunge ticks left, hits in a row
        Vec3 punchPos; // where his fist lands
    }

    private static final Map<UUID, Form> FORMS = new HashMap<>();
    private static final Set<String> INTRO = Set.of("PREPARING", "FALSE_WORLD", "WORLD_COLLAPSE", "TRANSFERRING",
            "VOID_REVEAL", "RIFT_FORMING", "BOSS_EMERGING");
    private static final Set<String> FIGHT = Set.of("FIGHT_ACTIVE", "FINISHER");
    private static Method hits, kind, motion, damage, hurtbox, ctxBoss, attacking, fighting;
    private static java.lang.reflect.Field origin, bossAi;

    private FlarialForm() {}

    public static boolean active(Player p) { return FORMS.containsKey(p.getUUID()); }

    public static void toggle(ServerPlayer p, boolean stand) {
        Form f = FORMS.get(p.getUUID());
        if (f != null) { end(p, f); return; }
        if (!TrueOneAboveMod.isTheAccount(p)) return;
        f = new Form();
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

    /** Attack wheel: fire one of his attacks at what you look at (else your last prey, else the nearest mob). */
    public static void cast(ServerPlayer p, String id, boolean hard) {
        Form f = FORMS.get(p.getUUID());
        if (f == null || !CASTS.contains(id)) return;
        if (id.equals("domain")) { domain(p, f); return; } // also closes it, even while he is hidden in the intro
        if (f.puppet == null) return;
        f.lastCast = p.server.getTickCount();
        clearDummy(f);
        LivingEntity t = aimed(p, f);
        if (t == null) t = target(f, p.serverLevel());
        if (t == null) t = nearest(p, f);
        if (t == null) t = dummy(p, f);
        if (t == null) return;
        f.target = t.getUUID();
        try {
            aiOrigin().set(f.brain, p.blockPosition()); // his attacks play out around you, in the domain too
            f.puppet.getClass().getMethod("forceAttack", String.class).invoke(f.puppet, hard && HARD.contains(id) ? id + "_hard" : id);
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().warn("Flarial cast {} failed", id, e);
        }
    }

    /** Nothing to aim at: an invisible stand-in where you look, so the move still plays out. */
    private static LivingEntity dummy(ServerPlayer p, Form f) {
        Vec3 eye = p.getEyePosition();
        HitResult block = p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(RANGE)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        Vec3 at = block.getType() != HitResult.Type.MISS ? block.getLocation() : eye.add(p.getLookAngle().scale(12.0D));
        var d = new net.minecraft.world.entity.decoration.ArmorStand(p.serverLevel(), at.x, at.y, at.z);
        d.setInvisible(true);
        d.setInvulnerable(true);
        d.setSilent(true);
        d.setNoGravity(true);
        if (!p.serverLevel().addFreshEntity(d)) return null;
        f.dummy = d;
        f.dummyAt = p.server.getTickCount();
        return d;
    }

    private static void clearDummy(Form f) {
        if (f.dummy != null) f.dummy.discard();
        f.dummy = null;
    }

    /** Open his real domain (his full entrance, mirror floor, voice and music; your prey comes too) or, inside it, leave. */
    private static void domain(ServerPlayer p, Form f) {
        if (f.enc != null) { leave(p, f); return; }
        LivingEntity t = target(f, p.serverLevel());
        List<ServerPlayer> who = t instanceof ServerPlayer sp && sp != p ? List.of(p, sp) : List.of(p);
        try {
            f.enc = manager().getClass().getMethod("start", MinecraftServer.class, java.util.Collection.class)
                    .invoke(manager(), p.server, who);
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().warn("Flarial domain: The Illusioner is a different version", e);
        }
        if (f.enc == null) { p.displayClientMessage(Component.literal("Your domain can't open right now"), true); return; }
        f.homeDim = p.level().dimension();
        f.home = p.position();
        f.pull = t != null && !(t instanceof Player) ? t.getUUID() : null;
    }

    private static Object manager() throws ReflectiveOperationException {
        return Class.forName(ILL + "encounter.EncounterManager").getMethod("get").invoke(null);
    }

    /** The encounter's phase name, or null once it is over or you are no longer in it. */
    private static String phase(ServerPlayer p, Form f) {
        try {
            Object m = manager();
            if (!(boolean) m.getClass().getMethod("isParticipant", UUID.class).invoke(m, p.getUUID())) return null;
            return ((Enum<?>) f.enc.getClass().getMethod("phase").invoke(f.enc)).name();
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            return null;
        }
    }

    /** At the fight's start his body (the encounter's boss) and brain become yours; your prey is brought in. */
    private static void adopt(ServerPlayer p, Form f) {
        try {
            Object id = f.enc.getClass().getMethod("bossId").invoke(f.enc);
            if (!(id instanceof UUID uuid) || !(p.serverLevel().getEntity(uuid) instanceof Mob boss)) return;
            java.lang.reflect.Field life = f.enc.getClass().getDeclaredField("boss");
            life.setAccessible(true);
            Object lc = life.get(f.enc);
            java.lang.reflect.Field ai = lc.getClass().getDeclaredField("ai");
            ai.setAccessible(true);
            Object brain = ai.get(lc);
            if (brain == null) return; // his AI is armed a moment later
            if (f.puppet != null && f.puppet != boss) f.puppet.discard(); // our stand-in steps aside for his real body
            f.puppet = boss;
            f.adopted = true;
            f.brain = brain;
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().debug("Flarial adopt failed", e);
            return;
        }
        ServerLevel from = f.homeDim == null ? null : p.server.getLevel(f.homeDim);
        if (f.pull != null && from != null && from.getEntity(f.pull) instanceof LivingEntity t && t.isAlive())
            move(t, p.serverLevel(), p.position().add(3.0D, 0.0D, 0.0D));
        f.pull = null;
    }

    /** Close the domain: the encounter returns the players; a non-player prey is carried home by hand. */
    private static void leave(ServerPlayer p, Form f) {
        LivingEntity t = target(f, p.serverLevel());
        Object enc = f.enc;
        f.enc = null;
        clearDummy(f);
        if (!f.adopted && f.puppet != null) f.puppet.discard(); // an adopted body is the encounter's to clear up
        f.puppet = null;
        f.brain = null;
        f.adopted = false;
        try {
            manager().getClass().getMethod("cancel", MinecraftServer.class, UUID.class, String.class)
                    .invoke(manager(), p.server, p.getUUID(), "flarial");
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().warn("Flarial domain close failed", e);
        }
        ServerLevel home = f.homeDim == null ? null : p.server.getLevel(f.homeDim);
        if (enc != null && t != null && !(t instanceof Player) && home != null && f.home != null)
            move(t, home, f.home.add(3.0D, 0.0D, 0.0D));
    }

    /** Stand mode: punching something makes it your prey (it glows; the domain brings it). */
    public static void mark(ServerPlayer p, Entity victim) {
        Form f = FORMS.get(p.getUUID());
        if (f == null || !f.stand || victim == f.puppet || !(victim instanceof LivingEntity l)) return;
        f.target = l.getUUID();
        l.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.GLOWING, 200, 0, false, false));
        p.displayClientMessage(Component.literal("Target: ").append(l.getDisplayName()), true);
    }

    /** Stand M1 (any attack click, air included) or one ORA of a held barrage: hits what you face, he lunges there. */
    public static void punch(ServerPlayer p, boolean ora) {
        Form f = FORMS.get(p.getUUID());
        if (f == null || !f.stand) return;
        long now = p.server.getTickCount();
        if (now - f.lastPunch < (ora ? 2 : 4)) return;
        f.combo = ora ? 0 : now - f.lastPunch > 30 ? 1 : f.combo + 1;
        f.lastPunch = now;
        ServerLevel lvl = p.serverLevel();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), end = eye.add(look.scale(4.5D));
        EntityHitResult eh = ProjectileUtil.getEntityHitResult(lvl, p, eye, end, p.getBoundingBox().expandTowards(look.scale(4.5D)).inflate(1.0D),
                e -> e instanceof LivingEntity && e.isPickable() && e != f.puppet && e != f.dummy && !ownPuppet(p, e));
        Vec3 hit;
        if (eh != null && eh.getEntity() instanceof LivingEntity l) {
            hit = eh.getLocation();
            boolean heavy = !ora && f.combo % 4 == 0;
            l.invulnerableTime = 0;
            if (l.hurt(p.damageSources().playerAttack(p), ora ? 3.0F : 8.0F) && (ora || heavy))
                l.knockback(ora ? 0.15D : 1.2D, p.getX() - l.getX(), p.getZ() - l.getZ());
        } else {
            HitResult bh = lvl.clip(new ClipContext(eye, eye.add(look.scale(3.0D)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
            hit = bh.getType() == HitResult.Type.MISS ? eye.add(look.scale(3.0D)) : bh.getLocation();
        }
        lvl.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, hit.x, hit.y, hit.z, ora ? 6 : 12, 0.25D, 0.25D, 0.25D, 0.3D);
        if (ora) lvl.sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK, hit.x, hit.y, hit.z, 1, 0.3D, 0.3D, 0.3D, 0.0D);
        lvl.playSound(null, hit.x, hit.y, hit.z, ora ? net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_WEAK : net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_STRONG,
                net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, ora ? 1.2F + p.getRandom().nextFloat() * 0.3F : 1.0F);
        if (ora) p.displayClientMessage(Component.literal("ORA ORA ORA!").withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD), true);
        f.punch = 6;
        f.punchPos = ora ? hit.add((p.getRandom().nextDouble() - 0.5D) * 0.6D, (p.getRandom().nextDouble() - 0.5D) * 0.4D, (p.getRandom().nextDouble() - 0.5D) * 0.6D) : hit;
        if (f.puppet != null) f.puppet.swing(ora && (f.left = !f.left) ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    /** Stand mode: right after a cast, a launch or drop never costs you fall damage. */
    public static boolean shielded(Player p) {
        Form f = FORMS.get(p.getUUID());
        return f != null && f.stand && p.getServer() != null && p.getServer().getTickCount() - f.lastCast < 60;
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
        // shortcut: anything of The Illusioner's (his body, ghosts, prisms) counts as his own while he is yours
        return attacker == f.puppet || attacker.getClass().getName().startsWith(ILL);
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
            if (f.enc != null) {
                String ph = phase(p, f);
                if (ph == null || (!INTRO.contains(ph) && !FIGHT.contains(ph))) { // over: back to your own body
                    f.enc = null;
                    if (f.adopted) { f.puppet = null; f.brain = null; }
                    f.adopted = false;
                } else if (FIGHT.contains(ph) && (!f.adopted || f.puppet == null || f.puppet.isRemoved())) {
                    adopt(p, f); // until it works, our own body stays with you
                }
            }
            if (f.dummy != null && server.getTickCount() - f.dummyAt > 200) clearDummy(f);
            if (f.stand && f.enc != null && !f.adopted && INTRO.contains(String.valueOf(phase(p, f)))) {
                // his entrance plays without him at your side; he returns as the fight's own boss
                if (f.puppet != null) f.puppet.discard();
                f.puppet = null;
                f.brain = null;
                p.setInvisible(p.hasEffect(MobEffects.INVISIBILITY));
                continue;
            }
            if (!f.adopted && (f.puppet == null || f.puppet.isRemoved() || f.puppet.level() != p.level() || !armed(f))) {
                if (f.puppet != null) f.puppet.discard();
                if (!spawn(p, f, p.blockPosition())) { end(p, f); it.remove(); continue; }
            }
            p.setInvisible(!f.stand || p.hasEffect(MobEffects.INVISIBILITY));
            follow(p, f);
            // always full: his phase changes and health-triggered attacks never fire by themselves
            if (f.puppet.getHealth() < f.puppet.getMaxHealth()) f.puppet.setHealth(f.puppet.getMaxHealth());
            if (f.stand) f.bar.removeAllPlayers(); // a Stand has no health bar
            else if (server.getTickCount() % 10 == 0) {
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
        if (f.stand && f.punch > 0 && f.punchPos != null) { // M1 lunge: between you and the blow, facing it
            f.punch--;
            Vec3 to = f.punchPos.subtract(0.0D, 1.0D, 0.0D), d = p.position().subtract(to).multiply(1.0D, 0.0D, 1.0D);
            Vec3 at = d.lengthSqr() > 1.0E-4D ? to.add(d.normalize()) : to;
            float yaw = (float) Math.toDegrees(Math.atan2(-(to.x - at.x), to.z - at.z));
            m.moveTo(at.x, at.y, at.z, yaw, 0.0F);
            m.setYHeadRot(yaw);
            m.setYBodyRot(yaw);
            m.setDeltaMovement(Vec3.ZERO);
            return;
        }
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
                        .selector(e -> e != f.puppet && e != f.dummy && !(e instanceof Player) && !e.getClass().getName().startsWith(ILL)),
                p, p.getX(), p.getY(), p.getZ(), p.getBoundingBox().inflate(32.0D));
    }

    private static void end(ServerPlayer p, Form f) {
        if (f.enc != null) leave(p, f);
        drop(f);
        p.setInvisible(p.hasEffect(MobEffects.INVISIBILITY));
        FORMS.remove(p.getUUID());
        p.displayClientMessage(Component.literal("Flarial fades"), true);
    }

    private static void drop(Form f) {
        clearDummy(f);
        if (f.puppet != null && !f.adopted) f.puppet.discard(); // an encounter's body is theirs to clear up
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

    private static void move(LivingEntity t, ServerLevel to, Vec3 at) {
        if (t instanceof ServerPlayer sp) sp.teleportTo(to, at.x, at.y, at.z, sp.getYRot(), sp.getXRot());
        else t.teleportTo(to, at.x, at.y, at.z, Set.of(), t.getYRot(), t.getXRot());
    }

    private static LivingEntity target(Form f, ServerLevel level) {
        if (f.target == null) return null;
        return level.getEntity(f.target) instanceof LivingEntity t && t.isAlive() && !t.isSpectator() ? t : null;
    }

    /** The living thing under the crosshair (not you or your puppet). */
    private static LivingEntity aimed(ServerPlayer p, Form f) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(RANGE));
        HitResult block = p.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p.level(), p, eye, end, new AABB(eye, end).inflate(1.0D),
                e -> e instanceof LivingEntity && e.isAlive() && e != f.puppet && e != f.dummy && !e.isSpectator(), 0.3F);
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }
}
