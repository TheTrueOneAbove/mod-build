package com.trueoneabove;

import com.mojang.logging.LogUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Starts The Illusioner's boss fight (shown as Flarial) on the player the caster points at. Soft dependency: reflection only. */
public final class JayRSkyBoss {
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();
    private static final double RANGE = 64.0D;

    private JayRSkyBoss() {}

    public static void summon(ServerPlayer p) {
        if (FlarialForm.active(p)) return; // as Flarial the key opens his attack wheel instead
        if (!TrueOneAboveMod.isTheOne(p) && !Powers.hasAuthority(p) && !Armor.wears(p, EquipmentSlot.HEAD)) return;
        long now = p.server.getTickCount();
        Long last = COOLDOWN.get(p.getUUID());
        if (last != null && now >= last && now - last < 200) return;

        ServerPlayer target = target(p);
        if (target == null) {
            p.displayClientMessage(Component.literal("Flarial needs a player to appear before"), true);
            return;
        }
        try {
            Class<?> mgr = Class.forName("com.fqkeh.illusioner.encounter.EncounterManager");
            Object m = mgr.getMethod("get").invoke(null);
            mgr.getMethod("start", net.minecraft.server.MinecraftServer.class, java.util.Collection.class)
                    .invoke(m, p.server, List.of(target));
            COOLDOWN.put(p.getUUID(), now);
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().warn("JayRSky boss: The Illusioner is missing or a different version", e);
            p.displayClientMessage(Component.literal("Flarial can't come: The Illusioner mod is missing"), true);
        }
    }

    /** The player under the crosshair, else the player nearest to where the look ray lands (within 8 blocks). */
    private static ServerPlayer target(ServerPlayer p) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(RANGE));
        HitResult block = p.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p.level(), p, eye, end,
                new AABB(eye, end).inflate(1.0D), e -> e instanceof ServerPlayer && e != p, 0.3F);
        if (hit != null) return (ServerPlayer) hit.getEntity();
        Vec3 at = end;
        return p.serverLevel().players().stream()
                .filter(o -> o.isAlive() && !o.isSpectator() && o.distanceToSqr(at) <= 64.0D)
                .min(Comparator.comparingDouble(o -> o.distanceToSqr(at)))
                .orElse(null);
    }
}
