package com.trueoneabove;

import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Flarial and Atlas tools: netherite with a 2% buff (mining speed, durability, attack speed; damage as close to
 * +2% as the vanilla tools allow).
 */
public final class JayRSkyTools {
    private JayRSkyTools() {}

    /** Flarial (0) / Atlas (1) tools, by item; -1 for anything else. */
    public static int kindOf(Item item) {
        if (item == ModContent.FLARIAL_PICKAXE.get() || item == ModContent.FLARIAL_AXE.get()
                || item == ModContent.FLARIAL_SHOVEL.get() || item == ModContent.FLARIAL_HOE.get()) return 0;
        if (item == ModContent.ATLAS_PICKAXE.get() || item == ModContent.ATLAS_AXE.get()
                || item == ModContent.ATLAS_SHOVEL.get() || item == ModContent.ATLAS_HOE.get()) return 1;
        return -1;
    }

    private static Item.Properties props() { return ModContent.props().rarity(Rarity.EPIC).fireResistant(); }

    private static void tip(int kind, Consumer<Component> tip) {
        tip.accept(Component.literal(kind == 0 ? "§cForged from Flarial" : "§9Forged from Atlas"));
        tip.accept(Component.literal("§7Netherite, §a+2%§7 speed and durability"));
    }

    public static Item pickaxe(int kind) {
        return new Item(props().pickaxe(JayRSkyGear.tier(kind), 1, JayRSkyGear.speed(-2.8F))) {
            @Override public void appendHoverText(ItemStack s, Item.TooltipContext c, TooltipDisplay d, Consumer<Component> t, TooltipFlag f) { tip(kind, t); }
        };
    }

    public static Item axe(int kind) {
        // netherite axe: 10 damage -> 10.2
        return new AxeItem(JayRSkyGear.tier(kind), 10.0F * JayRSkyGear.BUFF - 1.0F - 4.16F, JayRSkyGear.speed(-3.0F), props()) {
            @Override public void appendHoverText(ItemStack s, Item.TooltipContext c, TooltipDisplay d, Consumer<Component> t, TooltipFlag f) { tip(kind, t); }
        };
    }

    public static Item shovel(int kind) {
        // netherite shovel: 6.5 damage -> 6.63
        return new ShovelItem(JayRSkyGear.tier(kind), 6.5F * JayRSkyGear.BUFF - 1.0F - 4.16F, JayRSkyGear.speed(-3.0F), props()) {
            @Override public void appendHoverText(ItemStack s, Item.TooltipContext c, TooltipDisplay d, Consumer<Component> t, TooltipFlag f) { tip(kind, t); }
        };
    }

    public static Item hoe(int kind) {
        return new HoeItem(JayRSkyGear.tier(kind), -4, JayRSkyGear.speed(0.0F), props()) {
            @Override public void appendHoverText(ItemStack s, Item.TooltipContext c, TooltipDisplay d, Consumer<Component> t, TooltipFlag f) { tip(kind, t); }
        };
    }
}
