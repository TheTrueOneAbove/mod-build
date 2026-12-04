package com.trueoneabove.client;

import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The TheTrueOneAbove menu (mods, config, sky) lives in Options: a button in the screen's top-right corner. */
@Mod.EventBusSubscriber(modid = TrueOneAboveMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OptionsMenuButton {
    private OptionsMenuButton() {}

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof OptionsScreen options)) return;
        event.addListener(Button.builder(Component.literal("TheTrueOneAbove"),
                        b -> Minecraft.getInstance().setScreen(new ModMenuScreen(options)))
                .bounds(options.width - 124, 6, 118, 20).build());
    }
}
