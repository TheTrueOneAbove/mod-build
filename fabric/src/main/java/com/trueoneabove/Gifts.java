package com.trueoneabove;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * Every Flarial / Atlas item TheTrueOneAbove carries already has its enchantments: armor gets its Ward,
 * swords and tools get their Edge and Sunder (so any of them can cut the universe, ten times stronger).
 * Checked twice a second; an item is only touched when it is missing one.
 */
public final class Gifts {
    private Gifts() {}

    public static void tick(ServerPlayer sp) {
        if ((sp.tickCount % 10) != 0 || !TrueOneAboveMod.isTheOne(sp)) return;
        Inventory inv = sp.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) gift(inv.getItem(i));
    }

    private static void gift(ItemStack st) {
        if (st.isEmpty()) return;
        if (st.getItem() instanceof JayRSkyArmorItem a) {
            if (a.both) add(st, ModContent.FLARIAL_WARD.get());
            add(st, a.kind == 0 ? ModContent.FLARIAL_WARD.get() : ModContent.ATLAS_WARD.get());
            return;
        }
        int kind = -1;
        if (st.getItem() instanceof JayRSkySword s) kind = s.kind;
        else if (st.getItem() instanceof TieredItem t) {
            if (t.getTier() == JayRSkyGear.FLARIAL_TIER) kind = 0;
            else if (t.getTier() == JayRSkyGear.ATLAS_TIER) kind = 1;
        }
        if (kind < 0) return;
        add(st, kind == 0 ? ModContent.FLARIAL_EDGE.get() : ModContent.ATLAS_EDGE.get());
        add(st, kind == 0 ? ModContent.FLARIAL_SUNDER.get() : ModContent.ATLAS_SUNDER.get());
    }

    private static void add(ItemStack st, Enchantment e) {
        if (st.getEnchantmentLevel(e) <= 0) st.enchant(e, 1);
    }
}
