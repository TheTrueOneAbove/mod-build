package com.trueoneabove;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;

/**
 * Flarial / Atlas enchantments, for people who don't have the armor or swords.
 * Ward (any armor): that piece counts as a Flarial / Atlas piece of the same slot, with the same power.
 * Edge (any sword): the sword can cut the universe with Right Shift, like a Flarial / Atlas sword.
 * Flarial and Atlas versions of the same enchantment can't be combined.
 */
public class JayRSkyEnchant extends Enchantment {
    public final int kind;
    public final boolean ward;

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final EquipmentSlot[] HAND = {EquipmentSlot.MAINHAND};

    public JayRSkyEnchant(int kind, boolean ward) {
        super(Rarity.VERY_RARE, ward ? EnchantmentCategory.ARMOR : EnchantmentCategory.WEAPON, ward ? ARMOR : HAND);
        this.kind = kind;
        this.ward = ward;
    }

    @Override public int getMaxLevel() { return 1; }

    @Override public int getMinCost(int level) { return 25; }

    @Override public int getMaxCost(int level) { return 75; }

    @Override
    protected boolean checkCompatibility(Enchantment other) {
        return super.checkCompatibility(other) && !(other instanceof JayRSkyEnchant o && o.ward == ward);
    }

    @Override
    public boolean canEnchant(ItemStack stack) {
        // the real gear already has the power
        if (stack.getItem() instanceof JayRSkyArmorItem || stack.getItem() instanceof JayRSkySword) return false;
        return super.canEnchant(stack);
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack) {
        if (stack.getItem() instanceof JayRSkyArmorItem || stack.getItem() instanceof JayRSkySword) return false;
        return super.canApplyAtEnchantingTable(stack);
    }
}
