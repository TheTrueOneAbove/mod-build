package com.trueoneabove;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;

/** Materials for the Flarial and Atlas armor and swords (just above netherite). */
public final class JayRSkyGear {
    private JayRSkyGear() {}

    public enum Armor implements ArmorMaterial {
        FLARIAL(TrueOneAboveMod.MODID + ":flarial", 0),
        ATLAS(TrueOneAboveMod.MODID + ":atlas", 1);

        private final String name;
        public final int kind;

        Armor(String name, int kind) { this.name = name; this.kind = kind; }

        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            int base = switch (type) { case HELMET -> 11; case CHESTPLATE -> 16; case LEGGINGS -> 15; case BOOTS -> 13; };
            return base * 40;
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return switch (type) { case HELMET -> 3; case CHESTPLATE -> 8; case LEGGINGS -> 6; case BOOTS -> 3; };
        }

        @Override public int getEnchantmentValue() { return 18; }

        @Override public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_NETHERITE; }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(kind == 0 ? ModContent.FLARIAL.get() : ModContent.ATLAS.get());
        }

        @Override public String getName() { return name; }

        @Override public float getToughness() { return 3.5F; }

        @Override public float getKnockbackResistance() { return 0.15F; }
    }

    public static final Tier SWORD_TIER = new Tier() {
        @Override public int getUses() { return 2600; }
        @Override public float getSpeed() { return 10.0F; }
        @Override public float getAttackDamageBonus() { return 5.0F; }
        @Override public int getLevel() { return 4; }
        @Override public int getEnchantmentValue() { return 18; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.of(ModContent.FLARIAL.get(), ModContent.ATLAS.get()); }
    };
}
