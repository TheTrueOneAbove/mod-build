package com.trueoneabove.ability;

import com.trueoneabove.Monolith;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Damage and terrain rules shared by the God Wand abilities. */
public final class Spell {
    private Spell() {}

    public static final ResourceKey<DamageType> DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, "god_wand"));

    public static DamageSource source(ServerPlayer caster) {
        return new DamageSource(caster.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DAMAGE),
                null, caster);
    }

    /** Fair game for the caster's spells: not the caster, their pets, creative players or TheTrueOneAbove. */
    public static boolean target(LivingEntity e, ServerPlayer caster) {
        if (e == null || e == caster || !e.isAlive() || e.isRemoved() || e.isSpectator() || e.level() != caster.level()) return false;
        if (e instanceof ArmorStand) return false;
        if (e instanceof Player p && (p.isCreative() || TrueOneAboveMod.isTheOne(p))) return false;
        return !(e instanceof TamableAnimal t && caster.getUUID().equals((t.getOwnerReference() == null ? null : t.getOwnerReference().getUUID())));
    }

    /** One hit, through the usual half-second of invulnerability. */
    public static boolean hurt(LivingEntity e, ServerPlayer caster, float dmg) {
        if (!target(e, caster) || !(dmg > 0.0F)) return false;
        e.invulnerableTime = 0;
        boolean hit = e.hurtServer(caster.level(), source(caster), dmg);
        e.invulnerableTime = 0;
        return hit;
    }

    public static List<LivingEntity> around(ServerPlayer caster, Vec3 at, double r) {
        return caster.level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r),
                e -> target(e, caster) && e.getBoundingBox().getCenter().distanceToSqr(at) <= r * r);
    }

    /** Knock e away from at: out at speed, and up by lift. */
    public static void knock(LivingEntity e, Vec3 at, double speed, double lift) {
        Vec3 d = e.position().subtract(at);
        d = d.lengthSqr() < 1.0E-4D ? new Vec3(0.0D, 1.0D, 0.0D) : d.normalize();
        e.setDeltaMovement(d.x * speed, Math.max(d.y * speed, 0.0D) + lift, d.z * speed);
        e.hurtMarked = true;
    }

    /** A block an ability may break or move: not air, fluid, a block entity, bedrock-hard or the monolith. */
    public static boolean breakable(ServerLevel level, BlockPos p, BlockState st) {
        return !st.isAir() && !st.hasBlockEntity() && st.getFluidState().isEmpty() && st.getDestroySpeed(level, p) >= 0.0F
                && !st.is(Blocks.DRAGON_EGG) && !st.is(BlockTags.WITHER_IMMUNE) && !Monolith.protects(level, p)
                && level.getWorldBorder().isWithinBounds(p);
    }
}
