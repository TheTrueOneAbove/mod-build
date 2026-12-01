package com.trueoneabove.teto;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Teto armor. Strong, and cursed: see {@link TetoCurse}. */
public class TetoArmorItem extends ArmorItem {
    public TetoArmorItem(ArmorItem.Type type) {
        super(TetoGear.ARMOR, type, new Properties().rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal("§dFor Teto, everything."));
        tip.add(Component.literal("§4Putting this on takes hearts, forever."));
        tip.add(Component.literal("§8All four pieces leave you with 1 heart."));
        tip.add(Component.literal("§8While worn, every creature of Wonderland comes for you."));
    }
}
