package com.trueoneabove.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.NotNull;

/**
 * Flatlas armor's model: vanilla's armor model, except that the left arm and leg have their own place on the
 * (64x64) texture, so the armor can be Flarial on one side and Atlas on the other, split down the middle.
 */
public final class FlatlasModel {
    private FlatlasModel() {}

    private static HumanoidModel<LivingEntity> outer, inner;

    /** Like HumanoidArmorModel's mesh (1.0 out for helmet, chestplate and boots; 0.5 for leggings). */
    private static HumanoidModel<LivingEntity> bake(float grow) {
        CubeDeformation d = new CubeDeformation(grow);
        MeshDefinition mesh = HumanoidModel.createMesh(d, 0.0F);
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(40, 32).mirror()
                .addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, d), PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 16)
                .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, d.extend(-0.1F)), PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(0, 32).mirror()
                .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, d.extend(-0.1F)), PartPose.offset(1.9F, 12.0F, 0.0F));
        return new HumanoidModel<>(LayerDefinition.create(mesh, 64, 64).bakeRoot());
    }

    public static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        @Override
        public @NotNull HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot,
                                                                HumanoidModel<?> original) {
            if (!(stack.getItem() instanceof com.trueoneabove.JayRSkyArmorItem a) || !a.both) return original;
            if (slot == EquipmentSlot.LEGS) {
                if (inner == null) inner = bake(0.5F);
                return inner;
            }
            if (outer == null) outer = bake(1.0F);
            return outer;
        }
    };
}
