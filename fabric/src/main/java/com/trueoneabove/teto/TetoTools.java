package com.trueoneabove.teto;

import com.trueoneabove.ModContent;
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

/** The full Teto tool set. The sword and the axe are weapons: they hurt you every time you hit something. */
public final class TetoTools {
    private TetoTools() {}

    private static Item.Properties props() { return ModContent.props().rarity(Rarity.EPIC).fireResistant(); }

    private static void tip(Consumer<Component> t, boolean weapon) {
        t.accept(Component.literal("§dForged from Teto"));
        if (weapon) t.accept(Component.literal("§4Every hit costs you a heart."));
    }

    public static class Sword extends Item implements TetoWeapon {
        public Sword() { super(props().sword(TetoGear.TIER, 3, -2.4F)); }
        @Override public void appendHoverText(ItemStack s, Item.TooltipContext c, TooltipDisplay d, Consumer<Component> t, TooltipFlag f) { tip(t, true); }
    }

    public static class Axe extends AxeItem implements TetoWeapon {
        public Axe() { super(TetoGear.TIER, 5.0F, -3.0F, props()); }
        @Override public void appendHoverText(ItemStack s, Item.TooltipContext c, TooltipDisplay d, Consumer<Component> t, TooltipFlag f) { tip(t, true); }
    }

    public static Item pickaxe() {
        return new Item(props().pickaxe(TetoGear.TIER, 1, -2.8F)) {
            @Override public void appendHoverText(ItemStack s, Item.TooltipContext c, TooltipDisplay d, Consumer<Component> t, TooltipFlag f) { tip(t, false); }
        };
    }

    public static Item shovel() {
        return new ShovelItem(TetoGear.TIER, 1.5F, -3.0F, props()) {
            @Override public void appendHoverText(ItemStack s, Item.TooltipContext c, TooltipDisplay d, Consumer<Component> t, TooltipFlag f) { tip(t, false); }
        };
    }

    public static Item hoe() {
        return new HoeItem(TetoGear.TIER, -4, 0.0F, props()) {
            @Override public void appendHoverText(ItemStack s, Item.TooltipContext c, TooltipDisplay d, Consumer<Component> t, TooltipFlag f) { tip(t, false); }
        };
    }
}
