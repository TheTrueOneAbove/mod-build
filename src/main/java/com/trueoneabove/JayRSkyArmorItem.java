package com.trueoneabove;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * One piece of Flarial / Atlas / Flatlas armor. Each piece carries a piece of JayRSky's power (see {@link Armor}).
 * Flatlas is both, split down the middle, and never breaks.
 */
public class JayRSkyArmorItem extends ArmorItem {
    public final int kind;
    /** Flatlas: half Atlas, half Flarial. */
    public final boolean both;

    public JayRSkyArmorItem(JayRSkyGear.Armor material, ArmorItem.Type type) {
        super(material, type, new Properties().rarity(Rarity.EPIC).fireResistant());
        this.kind = material.kind;
        this.both = material.both;
    }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override public boolean isDamageable(ItemStack stack) { return !both && canBeDepleted(); }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        // called from Item's constructor, before our fields are set: the model itself checks for Flatlas
        consumer.accept(com.trueoneabove.client.FlatlasModel.EXTENSIONS);
    }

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
        if (both) {
            tip.add(Component.literal("§cFla§9tlas§7: half Flarial, half Atlas; counts as Atlas"));
            tip.add(Component.literal("§fUnbreakable"));
        }
        tip.add(Component.literal("§7Any piece: Flarial / Atlas swords can §fcut the universe§7."));
        tip.add(Component.literal("§7Full set: the §bPower of JayRSky§7 for as long as you wear it."));
    }
}
