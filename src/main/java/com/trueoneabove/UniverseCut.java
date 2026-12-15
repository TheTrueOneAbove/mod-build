package com.trueoneabove;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * "Cut the universe in half": a Flarial / Atlas sword swung by someone wearing JayRSky armor (or by
 * TheTrueOneAbove). A plane through the eye, tilted like a sword stroke, slices everything in front: entities
 * caught in it are struck and thrown apart. The world itself is left untouched.
 */
public final class UniverseCut {
    private UniverseCut() {}

    private static final Map<UUID, Integer> SIDE = new HashMap<>();

    public static boolean canCut(Player p) {
        return TrueOneAboveMod.isTheOne(p) || Armor.pieces(p) > 0;
    }

    private static void sound(ServerLevel level, Vec3 p, SoundEvent e, float vol, float pitch) {
        level.playSound(null, p.x, p.y, p.z, e, SoundSource.PLAYERS, vol, pitch);
    }

    public static void perform(ServerPlayer sp, int kind, InteractionHand hand) {
        if (!canCut(sp)) return;
        if (sp.getCooldowns().isOnCooldown(ModContent.FLARIAL_SWORD.get())) return;
        boolean full = TrueOneAboveMod.isTheOne(sp);
        int pieces = Armor.pieces(sp);
        boolean sunder = sunder(sp.getItemInHand(hand == null ? InteractionHand.MAIN_HAND : hand));
        // mountain-size cuts: up to ~128 blocks tall with full armor (192 for TheTrueOneAbove)
        double len = full ? 128.0D : 52.0D + 10.0D * pieces;
        double h = full ? 96.0D : 40.0D + 6.0D * pieces;
        float dmg = full ? 60.0F : 14.0F + 4.0F * pieces;
        if (sunder) {
            // Sunder: ten times the damage; the reach triples and the cut doubles in height
            dmg *= 10.0F;
            len = Math.min(256.0D, len * 3.0D);
            h = Math.min(160.0D, h * 2.0D);
        }
        ServerLevel level = sp.serverLevel();

        Vec3 o = sp.getEyePosition();
        Vec3 f = sp.getLookAngle().normalize();
        Vec3 right = f.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-4D) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(f).normalize();
        int side = SIDE.getOrDefault(sp.getUUID(), 1);
        SIDE.put(sp.getUUID(), -side);
        double th = Math.toRadians(32.0D) * side;
        Vec3 a = up.scale(Math.cos(th)).add(right.scale(Math.sin(th))).normalize();
        Vec3 n = f.cross(a).normalize();

        AABB box = new AABB(o, o.add(f.scale(len))).inflate(h + 2.0D);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != sp && e.isAlive() && !(e instanceof Player p && TrueOneAboveMod.isTheOne(p) && !full))) {
            Vec3 d = e.getBoundingBox().getCenter().subtract(o);
            double along = d.dot(f), across = d.dot(a), off = d.dot(n);
            if (along < 0.5D || along > len || Math.abs(across) > h || Math.abs(off) > 1.4D + e.getBbWidth() * 0.5D) continue;
            e.hurt(sp.damageSources().playerAttack(sp), dmg);
            e.setDeltaMovement(n.scale(off >= 0 ? 1.2D : -1.2D).add(0, 0.35D, 0));
            e.hurtMarked = true;
        }

        int vkind = (full ? 2 : kind) | (sunder ? 4 : 0);
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        o.x, o.y, o.z, 192.0D, level.dimension())),
                new Packets.Cut(sp.getUUID(), vkind, o, f, a, (float) len, (float) h));

        sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 2.0F, 0.6F);
        sound(level, o, SoundEvents.TRIDENT_RIPTIDE_3, 1.6F, 1.5F);
        sound(level, o.add(f.scale(len * 0.5D)), SoundEvents.WARDEN_SONIC_BOOM, full ? 3.0F : 1.8F, 1.6F);
        sound(level, o.add(f.scale(len * 0.5D)), SoundEvents.GLASS_BREAK, 3.0F, 0.5F);
        if (sunder) sound(level, o.add(f.scale(len * 0.5D)), SoundEvents.GENERIC_EXPLODE, 3.0F, 0.6F);

        int cd = full ? 30 : 60;
        sp.getCooldowns().addCooldown(ModContent.FLARIAL_SWORD.get(), cd);
        sp.getCooldowns().addCooldown(ModContent.ATLAS_SWORD.get(), cd);
        if (!(sp.getMainHandItem().getItem() instanceof JayRSkySword) && bladeKind(sp.getMainHandItem()) >= 0) {
            sp.getCooldowns().addCooldown(sp.getMainHandItem().getItem(), cd);
        }
        sp.swing(hand == null ? InteractionHand.MAIN_HAND : hand, true);
    }

    /** 0 = Flarial, 1 = Atlas, -1 = this item can't cut: a Flarial / Atlas sword, or any sword with Edge. */
    public static int bladeKind(ItemStack st) {
        if (st.getItem() instanceof JayRSkySword s) return s.kind;
        if (!st.isEnchanted()) return -1;
        if (st.getEnchantmentLevel(ModContent.ATLAS_EDGE.get()) > 0) return 1;
        if (st.getEnchantmentLevel(ModContent.FLARIAL_EDGE.get()) > 0) return 0;
        return -1;
    }

    /** Flarial / Atlas Sunder: the cut is ten times stronger. */
    public static boolean sunder(ItemStack st) {
        return st.isEnchanted() && (st.getEnchantmentLevel(ModContent.ATLAS_SUNDER.get()) > 0
                || st.getEnchantmentLevel(ModContent.FLARIAL_SUNDER.get()) > 0);
    }

    /** Right Shift with a sword in hand. */
    public static void request(ServerPlayer sp) {
        int k = bladeKind(sp.getMainHandItem());
        if (k >= 0) perform(sp, k, InteractionHand.MAIN_HAND);
    }

    public static void forget(UUID id) { SIDE.remove(id); }

    public static void reset() {
        SIDE.clear();
    }
}
