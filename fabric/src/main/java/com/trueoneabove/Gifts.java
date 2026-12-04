package com.trueoneabove;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceKey;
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
        for (int i = 0; i < inv.getContainerSize(); i++) gift(sp, inv.getItem(i));
    }

    private static void gift(ServerPlayer sp, ItemStack st) {
        if (st.isEmpty()) return;
        if (st.getItem() instanceof JayRSkyArmorItem a) {
            if (a.both) add(sp, st, Ench.FLARIAL_WARD);
            add(sp, st, a.kind == 0 ? Ench.FLARIAL_WARD : Ench.ATLAS_WARD);
            return;
        }
        int kind = -1;
        if (st.getItem() instanceof JayRSkySword s) kind = s.kind;
        else if (JayRSkyTools.kindOf(st.getItem()) >= 0) kind = JayRSkyTools.kindOf(st.getItem());
        if (kind < 0) return;
        add(sp, st, kind == 0 ? Ench.FLARIAL_EDGE : Ench.ATLAS_EDGE);
        add(sp, st, kind == 0 ? Ench.FLARIAL_SUNDER : Ench.ATLAS_SUNDER);
    }

    private static void add(ServerPlayer sp, ItemStack st, ResourceKey<Enchantment> e) {
        if (Ench.level(st, e) <= 0) st.enchant(Ench.holder(sp.level(), e), 1);
    }
}
