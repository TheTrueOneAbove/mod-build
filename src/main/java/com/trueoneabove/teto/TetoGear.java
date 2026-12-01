package com.trueoneabove.teto;

import com.trueoneabove.ModContent;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;

/** Teto armor and tool materials: netherite-strong, to make up (a little) for the curse. */
public final class TetoGear {
    private TetoGear() {}

    public static final ArmorMaterial ARMOR = new ArmorMaterial() {
        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return switch (type) { case HELMET -> 11; case CHESTPLATE -> 16; case LEGGINGS -> 15; case BOOTS -> 13; } * 37;
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return switch (type) { case HELMET -> 3; case CHESTPLATE -> 8; case LEGGINGS -> 6; case BOOTS -> 3; };
        }

        @Override public int getEnchantmentValue() { return 15; }
        @Override public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_NETHERITE; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.of(ModContent.TETO_INGOT.get()); }
        @Override public String getName() { return TrueOneAboveMod.MODID + ":teto"; }
        @Override public float getToughness() { return 3.0F; }
        @Override public float getKnockbackResistance() { return 0.1F; }
    };

    public static final Tier TIER = new Tier() {
        @Override public int getUses() { return 2031; }
        @Override public float getSpeed() { return 9.0F; }
        @Override public float getAttackDamageBonus() { return 4.5F; }
        @Override public int getLevel() { return 4; }
        @Override public int getEnchantmentValue() { return 15; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.of(ModContent.TETO_INGOT.get()); }
    };
}
