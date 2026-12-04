package com.trueoneabove.client;

import com.trueoneabove.TOAConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * In singleplayer, a pausing loading screen makes the built-in server pause, and pausing saves every dimension.
 * With wonderland.jar that's ~50 dimensions (plus Distant Horizons re-processing). 26.2's level-loading screen no
 * longer pauses; the progress screen still does, so mid-game it's swapped for a copy that doesn't. Arriving in
 * JayRSky in Atlas / Flarial armor skips the loading screen entirely.
 */
public final class TravelNoPause {
    private TravelNoPause() {}

    private static final class NoPauseProgress extends ProgressScreen {
        NoPauseProgress() {
            super(true);
            progressStartNoAbort(Component.translatable("connect.joining"));
        }

        @Override public boolean isPauseScreen() { return false; }
    }

    /** Whether the player wore Atlas / Flarial armor a tick ago (the new player's equipment arrives later). */
    private static boolean armored;

    public static void onTick(Minecraft mc) {
        if (mc.player != null && mc.level != null) armored = com.trueoneabove.Armor.pieces(mc.player) > 0;
    }

    /** Called before a screen opens. Returns the screen to open instead (the same one to leave it), or {@code CANCEL}. */
    public static final Screen CANCEL = null;

    public static Screen onOpen(Screen s) {
        if (s == null) return s;
        Class<?> c = s.getClass();
        if (c != ProgressScreen.class && c != LevelLoadingScreen.class) return s;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && armored && c == LevelLoadingScreen.class && com.trueoneabove.ModContent.isJayRSky(mc.level)) return CANCEL;
        if (c == ProgressScreen.class && mc.level != null && mc.hasSingleplayerServer() && TOAConfig.NO_PAUSE_SAVE_ON_TRAVEL.get())
            return new NoPauseProgress();
        return s;
    }
}
