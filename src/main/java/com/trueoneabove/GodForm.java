package com.trueoneabove;

import com.mojang.logging.LogUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.PacketDistributor;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * "Become God": wield the acts of The God Legacy mod (soft dependency, all reflection: its jar is not on our classpath).
 * Aim at a player and the real act lands on them; at a mob, holy lightning and his stone curse; at nothing, it lands on you.
 * While you are God his karma and wrath never touch you.
 */
public final class GodForm {
    private static final Set<UUID> GODS = new HashSet<>();
    private static final double RANGE = 64.0D;
    private static Method byId, fire, petrify, setKarma, setNext;
    private static float max;
    private static boolean broken;

    private GodForm() {}

    public static boolean active(Player p) { return GODS.contains(p.getUUID()); }

    private static boolean ready() {
        if (byId != null) return true;
        if (broken || !ModList.get().isLoaded("god")) return false;
        try {
            Class<?> ev = Class.forName("com.zeny0.god.events.Events"), karma = Class.forName("com.zeny0.god.karma.Karma");
            byId = ev.getMethod("byId", String.class);
            fire = ev.getMethod("fire", ServerPlayer.class, Class.forName("com.zeny0.god.events.Events$GodEvent"));
            petrify = Class.forName("com.zeny0.god.events.Petrify").getDeclaredMethod("petrify", Mob.class);
            petrify.setAccessible(true);
            setKarma = karma.getMethod("set", ServerPlayer.class, float.class);
            setNext = karma.getMethod("setNextEvent", ServerPlayer.class, long.class);
            max = karma.getField("MAX").getFloat(null);
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            broken = true; // a God mod update changed these: the form just stays off
            byId = null;
            LogUtils.getLogger().warn("God form unavailable", e);
            return false;
        }
    }

    public static void toggle(ServerPlayer p) {
        if (GODS.remove(p.getUUID())) {
            try { if (ready()) setNext.invoke(null, p, 0L); } catch (ReflectiveOperationException ignored) {} // 0 = his normal schedule again
            sync(p, false);
            p.displayClientMessage(Component.literal("You are mortal again."), true);
            return;
        }
        if (!TrueOneAboveMod.isTheAccount(p)) return;
        if (!ready()) { p.displayClientMessage(Component.literal("God can't come: The God Legacy mod is missing"), true); return; }
        GODS.add(p.getUUID());
        sync(p, true);
        p.displayClientMessage(Component.literal("You are God. Tap the Flarial key for the acts of God."), true);
    }

    /** One act from the wheel (the packet is untrusted: byId rejects unknown ids). */
    public static void cast(ServerPlayer p, String id) {
        if (!active(p) || !ready()) return;
        try {
            Optional<?> ev = (Optional<?>) byId.invoke(null, id);
            if (ev.isEmpty()) return;
            LivingEntity t = aimed(p);
            if (t instanceof Mob mob) { smite(p, mob); return; }
            fire.invoke(null, t instanceof ServerPlayer sp ? sp : p, ev.get());
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().warn("God act {} failed", id, e);
        }
    }

    private static void smite(ServerPlayer p, Mob mob) throws ReflectiveOperationException {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(p.serverLevel());
        if (bolt != null) {
            bolt.moveTo(mob.position());
            bolt.setVisualOnly(true); // the stone curse is the punishment; real lightning would burn the statue away
            p.serverLevel().addFreshEntity(bolt);
        }
        petrify.invoke(null, mob);
    }

    private static LivingEntity aimed(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(RANGE));
        HitResult block = p.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p.level(), p, eye, end, new AABB(eye, end).inflate(1.0D),
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator(), 0.3F);
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    /** Every tick: karma pinned at its best, his next act pushed out of reach, a ring of light over your head. */
    public static void tick(MinecraftServer server) {
        if (GODS.isEmpty() || !ready()) return;
        int now = server.getTickCount();
        for (UUID id : GODS) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            try {
                setKarma.invoke(null, p, max);
                setNext.invoke(null, p, p.level().getGameTime() + 1_000_000L);
            } catch (ReflectiveOperationException e) {
                LogUtils.getLogger().warn("God immunity failed", e);
            }
            if (now % 10 == 0) {
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4 + now * 0.05D;
                    p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX() + Math.cos(a) * 0.6D, p.getY() + 3.6D,
                            p.getZ() + Math.sin(a) * 0.6D, 1, 0, 0, 0, 0);
                }
            }
            if (now % 40 == 0) sync(p, true); // late joiners and new dimensions learn who is God
        }
    }

    private static void sync(ServerPlayer p, boolean on) {
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.ALL.noArg(), new Packets.GodState(p.getUUID(), on));
    }
}
