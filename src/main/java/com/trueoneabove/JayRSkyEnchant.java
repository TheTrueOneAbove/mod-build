package com.trueoneabove;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;

/**
 * Flarial / Atlas enchantments.
 * Ward (any armor): that piece counts as a Flarial / Atlas piece of the same slot, with the same power.
 * Edge (any sword): the sword can cut the universe with Right Shift, like a Flarial / Atlas sword.
 * Sunder (any sword, the Flarial / Atlas swords too): the cut is 10x stronger.
 * Flarial and Atlas versions of the same enchantment can't be combined.
 */
public class JayRSkyEnchant extends Enchantment {
    public static final int WARD = 0, EDGE = 1, SUNDER = 2;

    public final int kind;
    public final int type;

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final EquipmentSlot[] HAND = {EquipmentSlot.MAINHAND};

    public JayRSkyEnchant(int kind, int type) {
        super(Rarity.VERY_RARE, type == WARD ? EnchantmentCategory.ARMOR : EnchantmentCategory.WEAPON, type == WARD ? ARMOR : HAND);
        this.kind = kind;
        this.type = type;
    }

    @Override public int getMaxLevel() { return 1; }

    @Override public int getMinCost(int level) { return type == SUNDER ? 30 : 25; }

    @Override public int getMaxCost(int level) { return 75; }

    @Override public boolean isTreasureOnly() { return false; }

    @Override
    protected boolean checkCompatibility(Enchantment other) {
        return super.checkCompatibility(other) && !(other instanceof JayRSkyEnchant o && o.type == type);
    }

    private boolean redundant(ItemStack stack) {
        // the real armor / swords already have Ward / Edge built in; Sunder still stacks onto the real swords
        if (type == WARD) return stack.getItem() instanceof JayRSkyArmorItem;
        if (type == EDGE) return stack.getItem() instanceof JayRSkySword;
        return false;
    }

    @Override
    public boolean canEnchant(ItemStack stack) {
        return !redundant(stack) && super.canEnchant(stack);
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack) {
        return !redundant(stack) && super.canApplyAtEnchantingTable(stack);
    }
}
