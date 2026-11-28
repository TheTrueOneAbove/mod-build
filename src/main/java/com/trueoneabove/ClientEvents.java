package com.trueoneabove;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

public class ClientEvents {
    public static final KeyMapping BLACK_FLASH_KEY = new KeyMapping(
            "key.trueoneabove.black_flash",
            GLFW.GLFW_KEY_RIGHT_SHIFT,
            "key.categories.gameplay"
    );

    private static ResourceLocation whiteTexture = null;

    private static ResourceLocation getWhiteTexture() {
        if (whiteTexture == null) {
            NativeImage img = new NativeImage(64, 64, false);
            img.fillRect(0, 0, 64, 64, 0xFFFFFFFF);
            ResourceLocation id = new ResourceLocation(TrueOneAboveMod.MODID, "white_skin");
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
            whiteTexture = id;
        }
        return whiteTexture;
    }

    /**
     * Draws the already-posed player model a second time in full-bright white on top of the normal skin.
     * Because it reuses the vanilla model, sneaking, swimming, arm swings and the name tag all keep working.
     */
    public static class WhiteLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public WhiteLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                           AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (player.isInvisible()) return;
            getParentModel().renderToBuffer(poseStack, buffer.getBuffer(RenderType.eyes(getWhiteTexture())),
                    15728880, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    @Mod.EventBusSubscriber(modid = TrueOneAboveMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(BLACK_FLASH_KEY);
        }

        @SubscribeEvent
        public static void addLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                PlayerRenderer renderer = event.getSkin(skin);
                if (renderer != null) {
                    renderer.addLayer(new WhiteLayer(renderer));
                }
            }
        }
    }

    @Mod.EventBusSubscriber(modid = TrueOneAboveMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static class ForgeBusEvents {
        @SubscribeEvent
        public static void onKeyInput(InputEvent.Key event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) return;
            while (BLACK_FLASH_KEY.consumeClick()) {
                TrueOneAboveMod.PACKET_HANDLER.sendToServer(new TrueOneAboveMod.BlackFlashPacket());
            }
        }
    }
}
