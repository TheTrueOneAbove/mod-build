package com.trueoneabove.client;

import com.trueoneabove.TOAConfig;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * In singleplayer, changing dimension briefly shows a loading screen that counts as a pause screen. For that
 * split second the built-in server pauses, and pausing saves every dimension ("Saving and pausing game...").
 * With wonderland.jar that's ~50 dimensions, and with Distant Horizons every saved chunk is re-processed
 * for LODs too. That's a hitch on every rift, black hole and Will trip. These copies of the loading screens
 * simply don't pause; the normal autosave still runs on schedule.
 */
@Mod.EventBusSubscriber(modid = TrueOneAboveMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TravelNoPause {
    private TravelNoPause() {}

    private static final class NoPauseProgress extends ProgressScreen {
        NoPauseProgress() {
            super(true);
            progressStartNoAbort(Component.translatable("connect.joining"));
        }

        @Override public boolean isPauseScreen() { return false; }
    }

    private static final class NoPauseReceiving extends ReceivingLevelScreen {
        @Override public boolean isPauseScreen() { return false; }
    }

    @SubscribeEvent
    public static void onOpen(ScreenEvent.Opening event) {
        Screen s = event.getNewScreen();
        if (s == null) return;
        Class<?> c = s.getClass();
        if (c != ProgressScreen.class && c != ReceivingLevelScreen.class) return;
        Minecraft mc = Minecraft.getInstance();
        // only mid-game dimension changes in singleplayer: joining a world, multiplayer and menus are left alone
        if (mc.level == null || !mc.hasSingleplayerServer() || !TOAConfig.NO_PAUSE_SAVE_ON_TRAVEL.get()) return;
        event.setNewScreen(c == ProgressScreen.class ? new NoPauseProgress() : new NoPauseReceiving());
    }
}
