package com.trueoneabove;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** One piece of Flarial / Atlas armor. Each piece carries a piece of JayRSky's power (see {@link Armor}). */
public class JayRSkyArmorItem extends ArmorItem {
    public final int kind;

    public JayRSkyArmorItem(JayRSkyGear.Armor material, ArmorItem.Type type) {
        super(material, type, new Properties().rarity(Rarity.EPIC).fireResistant());
        this.kind = material.kind;
    }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        switch (getType()) {
            case HELMET -> {
                tip.add(Component.literal("§bSight of JayRSky§7: Night Vision, Regeneration"));
                tip.add(Component.literal("§8Jump + Right Shift: The Will of JayRSky"));
            }
            case CHESTPLATE -> tip.add(Component.literal("§bMight of JayRSky§7: Strength II, Resistance"));
            case LEGGINGS -> tip.add(Component.literal("§bStride of JayRSky§7: Speed II"));
            case BOOTS -> tip.add(Component.literal("§bSky of JayRSky§7: Jump Boost II, no fall damage"));
        }
        tip.add(Component.literal("§7Any piece: Flarial / Atlas swords can §fcut the universe§7."));
        tip.add(Component.literal("§7Full set: the §bPower of JayRSky§7 for as long as you wear it."));
    }
}
