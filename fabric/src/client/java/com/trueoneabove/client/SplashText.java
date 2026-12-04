package com.trueoneabove.client;

import com.mojang.math.Axis;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.util.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.util.Mth;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * The title screen's yellow splash text, animated iOS-style: when the menu appears the words land one by one
 * (rise, scale up, sharpen out of a blur), then the line settles into vanilla's gentle pulse.
 *
 * The vanilla splash is swapped for an empty one so it isn't drawn twice. Its field is found by type, so this
 * works with any mappings; if anything about the title screen is unexpected, vanilla's splash is left alone.
 */
public final class SplashText {
    private SplashText() {}

    private static final SplashRenderer EMPTY = new SplashRenderer(Component.empty());
    private static Field splashField, textField;
    private static boolean broken;

    private static TitleScreen owner;
    private static String text;
    private static long startMs = -1L;

    private static Field find(Class<?> in, Class<?> type) {
        for (Field f : in.getDeclaredFields()) {
            if (f.getType() == type && !Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }

    static void onInit(Screen screen) {
        if (broken || !(screen instanceof TitleScreen ts)) return;
        try {
            if (splashField == null) splashField = find(TitleScreen.class, SplashRenderer.class);
            if (textField == null) textField = find(SplashRenderer.class, Component.class);
            if (splashField == null || textField == null) { broken = true; return; }
            Object cur = splashField.get(ts);
            if (cur == null || cur == EMPTY) return;
            String s = ((Component) textField.get(cur)).getString();
            if (s == null || s.isEmpty()) return;
            // a resize re-runs init with a fresh splash: keep the one already playing on this screen
            if (owner != ts) {
                owner = ts;
                text = s;
                startMs = -1L;
            }
            splashField.set(ts, EMPTY);
        } catch (Throwable t) {
            broken = true;
        }
    }

    static void onRender(Screen screen, GuiGraphicsExtractor g) {
        if (broken || screen != owner || text == null) return;
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        // start once the title screen has faded in
        if (startMs < 0L) startMs = now + 650L;
        float t = (now - startMs) / 1000f;
        if (t < 0f) return;
        var font = mc.font;
        int w = screen.width;
        float settle = Fx.smooth((t - WordReveal.duration(text)) / 0.4f);
        float pulse = 1.8f - Mth.abs(Mth.sin((float) (now % 1000L) / 1000f * Mth.TWO_PI)) * 0.1f * settle;
        float f = pulse * 100f / (font.width(text) + 32);
        g.pose().pushMatrix();
        g.pose().translate(w / 2f + 90f, 70f);
        g.pose().rotate((float) Math.toRadians(-20f));
        g.pose().scale(f, f);
        WordReveal.draw(g, font, text, 0f, -8f, 0xFFFF00, t, 1f, true);
        g.pose().popMatrix();
    }

    static void onClose(Screen screen) {
        if (screen == owner) {
            owner = null;
            text = null;
        }
    }
}
