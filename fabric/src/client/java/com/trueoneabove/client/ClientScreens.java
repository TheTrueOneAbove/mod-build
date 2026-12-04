package com.trueoneabove.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;

/** Title-screen splash, the TheTrueOneAbove button in Options, and the travel screens. */
public final class ClientScreens {
    private ClientScreens() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(TravelNoPause::onTick);
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof TitleScreen) {
                SplashText.onInit(screen);
                ScreenEvents.afterExtract(screen).register((s, g, mx, my, pt) -> SplashText.onRender(s, g));
                ScreenEvents.remove(screen).register(SplashText::onClose);
            } else if (screen instanceof OptionsScreen options) {
                Screens.getWidgets(screen).add(Button.builder(Component.literal("TheTrueOneAbove"),
                                b -> mc.gui.setScreen(new ModMenuScreen(options)))
                        .bounds(options.width - 124, 6, 118, 20).build());
            }
        });
    }
}
