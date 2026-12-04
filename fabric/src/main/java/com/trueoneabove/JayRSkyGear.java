package com.trueoneabove;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;

/** Materials for the Flarial and Atlas armor, swords and tools. */
public final class JayRSkyGear {
    private JayRSkyGear() {}

    /** Netherite plus 2%. */
    public static final float BUFF = 1.02F;

    public static TagKey<Item> itemTag(String name) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, name));
    }

    public static ResourceKey<EquipmentAsset> asset(String name) {
        return ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, name));
    }

    public static Map<ArmorType, Integer> defense(int boots, int legs, int chest, int helmet, int body) {
        Map<ArmorType, Integer> m = new EnumMap<>(ArmorType.class);
        m.put(ArmorType.BOOTS, boots);
        m.put(ArmorType.LEGGINGS, legs);
        m.put(ArmorType.CHESTPLATE, chest);
        m.put(ArmorType.HELMET, helmet);
        m.put(ArmorType.BODY, body);
        return m;
    }

    public enum Armor {
        FLARIAL("flarial", 0, false),
        ATLAS("atlas", 1, false),
        /** Half Atlas, half Flarial: unbreakable, a little stronger than either, and counts as Atlas. */
        FLATLAS("flatlas", 1, true);

        public final int kind;
        /** Flatlas: both at once. */
        public final boolean both;
        public final ArmorMaterial material;

        Armor(String name, int kind, boolean both) {
            this.kind = kind;
            this.both = both;
            this.material = new ArmorMaterial(
                    both ? 1 : 40,
                    both ? defense(4, 7, 9, 4, 12) : defense(3, 6, 8, 3, 11),
                    both ? 22 : 18,
                    SoundEvents.ARMOR_EQUIP_NETHERITE,
                    both ? 4.5F : 3.5F,
                    both ? 0.25F : 0.15F,
                    itemTag(both ? "repairs_flatlas" : kind == 0 ? "repairs_flarial" : "repairs_atlas"),
                    asset(name));
        }
    }

    /**
     * Swords and tools: netherite (2031 uses, speed 9, +4 damage) with a 2% buff. The attack bonus is 4.16 so the
     * sword lands at exactly 8.16 (netherite's 8 plus 2%).
     */
    public static ToolMaterial tier(int kind) { return kind == 0 ? FLARIAL_TIER : ATLAS_TIER; }

    public static final ToolMaterial FLARIAL_TIER = new ToolMaterial(BlockTags.INCORRECT_FOR_NETHERITE_TOOL,
            Math.round(2031 * BUFF), 9.0F * BUFF, 4.16F, 15, itemTag("repairs_flarial"));
    public static final ToolMaterial ATLAS_TIER = new ToolMaterial(BlockTags.INCORRECT_FOR_NETHERITE_TOOL,
            Math.round(2031 * BUFF), 9.0F * BUFF, 4.16F, 15, itemTag("repairs_atlas"));

    /** Netherite attack speed (as shown in game) plus 2%, converted back to the item's modifier. */
    public static float speed(float netheriteModifier) { return (4.0F + netheriteModifier) * BUFF - 4.0F; }
}
