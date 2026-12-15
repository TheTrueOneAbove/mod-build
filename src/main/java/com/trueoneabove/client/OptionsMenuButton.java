package com.trueoneabove.client;

import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The TheTrueOneAbove menu (mods, config, sky) lives in Options: a half-width button beside Done, in the vanilla grid. */
@Mod.EventBusSubscriber(modid = TrueOneAboveMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OptionsMenuButton {
    private OptionsMenuButton() {}

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof OptionsScreen options)) return;
        Button.Builder open = Button.builder(Component.literal("TheTrueOneAbove"),
                b -> Minecraft.getInstance().setScreen(new ModMenuScreen(options)));
        for (var l : event.getListenersList()) {
            if (l instanceof Button done && done.getMessage().equals(CommonComponents.GUI_DONE)) {
                int x = done.getX(), w = done.getWidth(), half = (w - 4) / 2;
                done.setWidth(half);
                done.setX(x + w - half);
                event.addListener(open.bounds(x, done.getY(), half, done.getHeight()).build());
                return;
            }
        }
        // another mod reshaped the screen: fall back to the top-right corner
        event.addListener(open.bounds(options.width - 124, 6, 118, 20).build());
    }
}
