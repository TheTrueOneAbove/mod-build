package com.trueoneabove.teto;

import com.trueoneabove.ModContent;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.ArmorType;

/** Teto armor. Strong, and cursed: see {@link TetoCurse}. */
public class TetoArmorItem extends Item {
    public TetoArmorItem(ArmorType type) {
        super(ModContent.props().humanoidArmor(TetoGear.ARMOR, type).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext c, TooltipDisplay d, Consumer<Component> tip, TooltipFlag flag) {
        tip.accept(Component.literal("§dFor Teto, everything."));
        tip.accept(Component.literal("§4Putting this on takes hearts, forever."));
        tip.accept(Component.literal("§8All four pieces leave you with 1 heart."));
        tip.accept(Component.literal("§8While worn, every creature of Wonderland comes for you."));
    }
}
