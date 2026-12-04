package com.trueoneabove;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;

/**
 * Flarial / Atlas enchantments. Enchantments are data now (data/trueoneabove/enchantment/*.json); the behaviour
 * lives in code that checks for them:
 * Ward (any armor): that piece counts as a Flarial / Atlas piece of the same slot, with the same power.
 * Edge (any sword): the sword can cut the universe with Right Shift, like a Flarial / Atlas sword.
 * Sunder (any sword, the Flarial / Atlas swords too): the cut is 10x stronger.
 */
public final class Ench {
    private Ench() {}

    private static ResourceKey<Enchantment> key(String name) {
        return ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, name));
    }

    public static final ResourceKey<Enchantment> FLARIAL_WARD = key("flarial_ward");
    public static final ResourceKey<Enchantment> ATLAS_WARD = key("atlas_ward");
    public static final ResourceKey<Enchantment> FLARIAL_EDGE = key("flarial_edge");
    public static final ResourceKey<Enchantment> ATLAS_EDGE = key("atlas_edge");
    public static final ResourceKey<Enchantment> FLARIAL_SUNDER = key("flarial_sunder");
    public static final ResourceKey<Enchantment> ATLAS_SUNDER = key("atlas_sunder");

    /** The level of an enchantment on a stack, by key (no registry needed). */
    public static int level(ItemStack st, ResourceKey<Enchantment> key) {
        if (st == null || st.isEmpty() || !st.isEnchanted()) return 0;
        for (var e : st.getEnchantments().entrySet()) {
            if (e.getKey().is(key)) return e.getIntValue();
        }
        return 0;
    }

    public static Holder<Enchantment> holder(Level level, ResourceKey<Enchantment> key) {
        return level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }
}
