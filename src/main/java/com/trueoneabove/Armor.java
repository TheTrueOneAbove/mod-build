package com.trueoneabove;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Flarial / Atlas armor. Each piece carries a piece of JayRSky's power; Flarial and Atlas pieces can be mixed.
 * Helmet: sight (Night Vision, Regeneration, the Will). Chestplate: might (Strength II, Resistance).
 * Leggings: stride (Speed II). Boots: sky (Jump Boost II, no fall damage). All four: the Power of JayRSky,
 * permanently, until a piece comes off.
 */
public final class Armor {
    private Armor() {}

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Set<UUID> FULL = new HashSet<>();

    public static boolean wears(Player p, EquipmentSlot slot) {
        return p != null && p.getItemBySlot(slot).getItem() instanceof JayRSkyArmorItem;
    }

    public static int pieces(Player p) {
        if (p == null) return 0;
        int n = 0;
        for (EquipmentSlot s : SLOTS) if (p.getItemBySlot(s).getItem() instanceof JayRSkyArmorItem) n++;
        return n;
    }

    public static boolean fullSet(Player p) { return pieces(p) == 4; }

    /** 0 = Flarial, 1 = Atlas: the chestplate decides, else the first piece found. */
    public static int kind(Player p) {
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.getItem() instanceof JayRSkyArmorItem a) return a.kind;
        for (EquipmentSlot s : SLOTS) if (p.getItemBySlot(s).getItem() instanceof JayRSkyArmorItem a) return a.kind;
        return -1;
    }

    public static void tick(ServerPlayer sp) {
        boolean h = wears(sp, EquipmentSlot.HEAD), c = wears(sp, EquipmentSlot.CHEST),
                l = wears(sp, EquipmentSlot.LEGS), b = wears(sp, EquipmentSlot.FEET);
        boolean full = h && c && l && b;
        boolean was = FULL.contains(sp.getUUID());
        if (!h && !c && !l && !b && !was) return;
        boolean one = TrueOneAboveMod.isTheOne(sp);
        if (!one) {
            if (h) {
                Powers.keep(sp, MobEffects.NIGHT_VISION, 300, 240, 0);
                Powers.keep(sp, MobEffects.REGENERATION, 40, 20, 0);
            } else {
                MobEffectInstance nv = sp.getEffect(MobEffects.NIGHT_VISION);
                if (nv != null && !nv.isVisible() && nv.getDuration() <= 300) sp.removeEffect(MobEffects.NIGHT_VISION);
            }
            if (c) {
                Powers.keep(sp, MobEffects.DAMAGE_BOOST, 40, 20, 1);
                Powers.keep(sp, MobEffects.DAMAGE_RESISTANCE, 40, 20, full ? 1 : 0);
            }
            if (l) Powers.keep(sp, MobEffects.MOVEMENT_SPEED, 40, 20, 1);
            if (b) {
                Powers.keep(sp, MobEffects.JUMP, 40, 20, 1);
                sp.fallDistance = 0.0F;
            }
        }
        if (full && !was) {
            FULL.add(sp.getUUID());
            int kind = kind(sp);
            // one-tick "grant": plays the empowerment burst everywhere; the set itself keeps the power on
            TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> sp),
                    new Packets.Empower(sp.getUUID(), kind, 1));
            sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.5F, 1.4F);
            sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7F, 1.4F);
            if (!one) sp.sendSystemMessage(Component.literal("§bThe armor awakens: you hold the Power of JayRSky while you wear it."));
        } else if (!full && was) {
            FULL.remove(sp.getUUID());
            if (!one && !sp.hasEffect(ModContent.AUTHORITY.get())) {
                Powers.stripBuffs(sp);
                sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.2F, 1.2F);
                sp.sendSystemMessage(Component.literal("§7§oThe Power of JayRSky leaves with the armor."));
            }
        }
    }

    public static void forget(UUID id) { FULL.remove(id); }

    public static void reset() { FULL.clear(); }
}
