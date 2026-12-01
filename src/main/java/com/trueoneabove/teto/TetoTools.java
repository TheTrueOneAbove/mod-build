package com.trueoneabove.teto;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The full Teto tool set. The sword and the axe are weapons: they hurt you every time you hit something. */
public final class TetoTools {
    private TetoTools() {}

    private static Item.Properties props() { return new Item.Properties().rarity(Rarity.EPIC).fireResistant(); }

    private static void tip(List<Component> t, boolean weapon) {
        t.add(Component.literal("§dForged from Teto"));
        if (weapon) t.add(Component.literal("§4Every hit costs you a heart."));
    }

    public static class Sword extends SwordItem implements TetoWeapon {
        public Sword() { super(TetoGear.TIER, 3, -2.4F, props()); }
        @Override public void appendHoverText(ItemStack s, @Nullable Level l, List<Component> t, TooltipFlag f) { tip(t, true); }
    }

    public static class Axe extends AxeItem implements TetoWeapon {
        public Axe() { super(TetoGear.TIER, 5.0F, -3.0F, props()); }
        @Override public void appendHoverText(ItemStack s, @Nullable Level l, List<Component> t, TooltipFlag f) { tip(t, true); }
    }

    public static Item pickaxe() {
        return new PickaxeItem(TetoGear.TIER, 1, -2.8F, props()) {
            @Override public void appendHoverText(ItemStack s, @Nullable Level l, List<Component> t, TooltipFlag f) { tip(t, false); }
        };
    }

    public static Item shovel() {
        return new ShovelItem(TetoGear.TIER, 1.5F, -3.0F, props()) {
            @Override public void appendHoverText(ItemStack s, @Nullable Level l, List<Component> t, TooltipFlag f) { tip(t, false); }
        };
    }

    public static Item hoe() {
        return new HoeItem(TetoGear.TIER, -4, 0.0F, props()) {
            @Override public void appendHoverText(ItemStack s, @Nullable Level l, List<Component> t, TooltipFlag f) { tip(t, false); }
        };
    }
}
