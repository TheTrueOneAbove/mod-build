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
import java.util.Map;
import java.util.WeakHashMap;
import java.util.Set;
import java.util.UUID;

/**
 * Flarial / Atlas armor. Each piece carries a piece of JayRSky's power; Flarial and Atlas pieces can be mixed.
 * Helmet: sight (Night Vision, Regeneration, the Will). Chestplate: might (Strength II, Resistance).
 * Leggings: stride (Speed II). Boots: sky (Jump Boost II, no fall damage). All four: the Power of JayRSky,
 * permanently, until a piece comes off. Any armor enchanted with Flarial / Atlas Ward counts as a piece.
 */
public final class Armor {
    private Armor() {}

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Set<UUID> FULL = new HashSet<>();

    /**
     * Which slots carry JayRSky power (bits 0..3 = head, chest, legs, feet) and the kind of each (bits 4..7 set =
     * Atlas). A Flarial / Atlas piece counts, and so does any armor with Flarial / Atlas Ward. Cached per player
     * per tick (one map per side, so the integrated server and the client never share one), because this is
     * asked many times a tick and reading enchantments parses NBT.
     */
    private static final Map<Player, long[]> CACHE_SERVER = new WeakHashMap<>(), CACHE_CLIENT = new WeakHashMap<>();

    private static int mask(Player p) {
        Map<Player, long[]> cache = p.level().isClientSide ? CACHE_CLIENT : CACHE_SERVER;
        long[] c = cache.get(p);
        long now = p.tickCount;
        if (c != null && c[0] == now) return (int) c[1];
        int m = 0;
        for (int i = 0; i < 4; i++) {
            int k = kindOf(p.getItemBySlot(SLOTS[i]));
            if (k >= 0) m |= (1 << i) | (k == 1 ? 1 << (4 + i) : 0);
        }
        if (c == null) cache.put(p, new long[]{now, m});
        else { c[0] = now; c[1] = m; }
        return m;
    }

    /** 0 = Flarial, 1 = Atlas, -1 = no JayRSky power in this stack. */
    public static int kindOf(ItemStack st) {
        if (st.isEmpty()) return -1;
        if (st.getItem() instanceof JayRSkyArmorItem a) return a.kind;
        if (!st.isEnchanted()) return -1;
        if (st.getEnchantmentLevel(ModContent.ATLAS_WARD.get()) > 0) return 1;
        if (st.getEnchantmentLevel(ModContent.FLARIAL_WARD.get()) > 0) return 0;
        return -1;
    }

    private static int index(EquipmentSlot slot) {
        return switch (slot) { case HEAD -> 0; case CHEST -> 1; case LEGS -> 2; case FEET -> 3; default -> -1; };
    }

    public static boolean wears(Player p, EquipmentSlot slot) {
        int i = index(slot);
        return p != null && i >= 0 && (mask(p) & (1 << i)) != 0;
    }

    public static int pieces(Player p) {
        return p == null ? 0 : Integer.bitCount(mask(p) & 0xF);
    }

    /** How many of the worn pieces are Atlas (real Atlas armor, or any armor with Atlas Ward). */
    public static int atlasPieces(Player p) {
        if (p == null) return 0;
        int m = mask(p);
        return Integer.bitCount((m >> 4) & m & 0xF);
    }

    public static boolean fullSet(Player p) { return p != null && (mask(p) & 0xF) == 0xF; }

    /** 0 = Flarial, 1 = Atlas: the chestplate decides, else the first piece found. */
    public static int kind(Player p) {
        int m = mask(p);
        if ((m & 2) != 0) return (m >> 5) & 1;
        for (int i = 0; i < 4; i++) if ((m & (1 << i)) != 0) return (m >> (4 + i)) & 1;
        return -1;
    }

    public static void tick(ServerPlayer sp) {
        int m = mask(sp);
        boolean h = (m & 1) != 0, c = (m & 2) != 0, l = (m & 4) != 0, b = (m & 8) != 0;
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
