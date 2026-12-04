package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.trueoneabove.TrueOneAboveMod;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Flatlas armor's model: vanilla's armor model, except that the left arm and leg have their own place on the
 * (64x64) texture, so the armor can be Flarial on one side and Atlas on the other, split down the middle.
 */
public final class FlatlasModel {
    private FlatlasModel() {}

    private static final Identifier OUTER = Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, "textures/entity/equipment/humanoid/flatlas.png");
    private static final Identifier INNER = Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, "textures/entity/equipment/humanoid_leggings/flatlas.png");

    private static final Map<EquipmentSlot, HumanoidModel<HumanoidRenderState>> MODELS = new EnumMap<>(EquipmentSlot.class);

    /** Like vanilla's armor mesh (1.0 out for helmet, chestplate and boots; 0.5 for leggings), one model a slot. */
    private static HumanoidModel<HumanoidRenderState> bake(EquipmentSlot slot) {
        CubeDeformation d = new CubeDeformation(slot == EquipmentSlot.LEGS ? 0.5F : 1.0F);
        MeshDefinition mesh = HumanoidModel.createMesh(d, 0.0F);
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(40, 32).mirror()
                .addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, d), PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 16)
                .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, d.extend(-0.1F)), PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(0, 32).mirror()
                .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, d.extend(-0.1F)), PartPose.offset(1.9F, 12.0F, 0.0F));
        switch (slot) {
            case HEAD -> root.retainPartsAndChildren(Set.of("head"));
            case CHEST -> root.retainExactParts(Set.of("body", "left_arm", "right_arm"));
            case LEGS -> root.retainExactParts(Set.of("body", "left_leg", "right_leg"));
            default -> root.retainExactParts(Set.of("left_leg", "right_leg"));
        }
        return new HumanoidModel<>(LayerDefinition.create(mesh, 64, 64).bakeRoot());
    }

    private static final ArmorRenderer RENDERER = (PoseStack ps, net.minecraft.client.renderer.SubmitNodeCollector collector,
                                                  net.minecraft.world.item.ItemStack stack, HumanoidRenderState state,
                                                  EquipmentSlot slot, int light, HumanoidModel<HumanoidRenderState> context) -> {
        HumanoidModel<HumanoidRenderState> model = MODELS.computeIfAbsent(slot, FlatlasModel::bake);
        ArmorRenderer.submitTransformCopyingModel(context, state, model, state, false, collector, ps,
                RenderTypes.armorCutoutNoCull(slot == EquipmentSlot.LEGS ? INNER : OUTER), light,
                OverlayTexture.NO_OVERLAY, 0, null);
    };

    public static void register() {
        ArmorRenderer.register(RENDERER, com.trueoneabove.ModContent.FLATLAS_HELMET.get(),
                com.trueoneabove.ModContent.FLATLAS_CHESTPLATE.get(), com.trueoneabove.ModContent.FLATLAS_LEGGINGS.get(),
                com.trueoneabove.ModContent.FLATLAS_BOOTS.get());
    }
}
