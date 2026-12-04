package com.trueoneabove.teto;

import com.trueoneabove.JayRSkyGear;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.equipment.ArmorMaterial;

/** Teto armor and tool materials: netherite-strong, to make up (a little) for the curse. */
public final class TetoGear {
    private TetoGear() {}

    public static final ArmorMaterial ARMOR = new ArmorMaterial(37, JayRSkyGear.defense(3, 6, 8, 3, 11), 15,
            SoundEvents.ARMOR_EQUIP_NETHERITE, 3.0F, 0.1F, JayRSkyGear.itemTag("repairs_teto"), JayRSkyGear.asset("teto"));

    public static final ToolMaterial TIER = new ToolMaterial(BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 2031, 9.0F, 4.5F, 15,
            JayRSkyGear.itemTag("repairs_teto"));
}
