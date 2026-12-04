package com.trueoneabove;

import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.ArmorType;

/**
 * One piece of Flarial / Atlas / Flatlas armor. Each piece carries a piece of JayRSky's power (see {@link Armor}).
 * Flatlas is both, split down the middle, and never breaks.
 */
public class JayRSkyArmorItem extends Item {
    public final int kind;
    /** Flatlas: half Atlas, half Flarial. */
    public final boolean both;
    public final ArmorType type;

    public JayRSkyArmorItem(JayRSkyGear.Armor material, ArmorType type) {
        super(props(material, type));
        this.kind = material.kind;
        this.both = material.both;
        this.type = type;
    }

    private static Item.Properties props(JayRSkyGear.Armor material, ArmorType type) {
        Item.Properties p = ModContent.props().humanoidArmor(material.material, type).rarity(Rarity.EPIC).fireResistant();
        if (material.both) p = p.component(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        return p;
    }

    public ArmorType getType() { return type; }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, TooltipDisplay display, Consumer<Component> tip, TooltipFlag flag) {
        switch (type) {
            case HELMET -> {
                tip.accept(Component.literal("§bSight of JayRSky§7: Night Vision, Regeneration"));
                tip.accept(Component.literal("§8Jump + Right Shift: The Will of JayRSky"));
            }
            case CHESTPLATE -> tip.accept(Component.literal("§bMight of JayRSky§7: Strength II, Resistance"));
            case LEGGINGS -> tip.accept(Component.literal("§bStride of JayRSky§7: Speed II"));
            case BOOTS -> tip.accept(Component.literal("§bSky of JayRSky§7: Jump Boost II, no fall damage"));
            default -> {}
        }
        if (both) {
            tip.accept(Component.literal("§cFla§9tlas§7: half Flarial, half Atlas; counts as Atlas"));
            tip.accept(Component.literal("§fUnbreakable"));
        }
        tip.accept(Component.literal("§7Any piece: Flarial / Atlas swords can §fcut the universe§7."));
        tip.accept(Component.literal("§7Full set: the §bPower of JayRSky§7 for as long as you wear it."));
    }
}
