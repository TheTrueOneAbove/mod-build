package com.trueoneabove;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;

/** Materials for the Flarial and Atlas armor, swords and tools. */
public final class JayRSkyGear {
    private JayRSkyGear() {}

    /** Netherite plus 2%. */
    public static final float BUFF = 1.02F;

    public enum Armor implements ArmorMaterial {
        FLARIAL(TrueOneAboveMod.MODID + ":flarial", 0, false),
        ATLAS(TrueOneAboveMod.MODID + ":atlas", 1, false),
        /** Half Atlas, half Flarial: unbreakable, a little stronger than either, and counts as Atlas. */
        FLATLAS(TrueOneAboveMod.MODID + ":flatlas", 1, true);

        private final String name;
        public final int kind;
        /** Flatlas: both at once. */
        public final boolean both;

        Armor(String name, int kind, boolean both) { this.name = name; this.kind = kind; this.both = both; }

        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            if (both) return 0; // never wears out
            int base = switch (type) { case HELMET -> 11; case CHESTPLATE -> 16; case LEGGINGS -> 15; case BOOTS -> 13; };
            return base * 40;
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            if (both) return switch (type) { case HELMET -> 4; case CHESTPLATE -> 9; case LEGGINGS -> 7; case BOOTS -> 4; };
            return switch (type) { case HELMET -> 3; case CHESTPLATE -> 8; case LEGGINGS -> 6; case BOOTS -> 3; };
        }

        @Override public int getEnchantmentValue() { return both ? 22 : 18; }

        @Override public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_NETHERITE; }

        @Override
        public Ingredient getRepairIngredient() {
            if (both) return Ingredient.of(ModContent.FLARIAL.get(), ModContent.ATLAS.get());
            return Ingredient.of(kind == 0 ? ModContent.FLARIAL.get() : ModContent.ATLAS.get());
        }

        @Override public String getName() { return name; }

        @Override public float getToughness() { return both ? 4.5F : 3.5F; }

        @Override public float getKnockbackResistance() { return both ? 0.25F : 0.15F; }
    }

    /**
     * Swords and tools: netherite (2031 uses, speed 9, +4 damage, level 4) with a 2% buff. The attack bonus is
     * 4.16 so the sword lands at exactly 8.16 (netherite's 8 plus 2%).
     */
    public static final class GearTier implements Tier {
        private final int kind;

        GearTier(int kind) { this.kind = kind; }

        @Override public int getUses() { return Math.round(2031 * BUFF); }
        @Override public float getSpeed() { return 9.0F * BUFF; }
        @Override public float getAttackDamageBonus() { return 4.16F; }
        @Override public int getLevel() { return 4; }
        @Override public int getEnchantmentValue() { return 15; }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(kind == 0 ? ModContent.FLARIAL.get() : ModContent.ATLAS.get());
        }
    }

    public static final Tier FLARIAL_TIER = new GearTier(0);
    public static final Tier ATLAS_TIER = new GearTier(1);

    public static Tier tier(int kind) { return kind == 0 ? FLARIAL_TIER : ATLAS_TIER; }

    /** Netherite attack speed (as shown in game) plus 2%, converted back to the item's modifier. */
    public static float speed(float netheriteModifier) { return (4.0F + netheriteModifier) * BUFF - 4.0F; }
}
