package com.trueoneabove.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * iOS-style text entrance: the words come in one after another, each rising a few pixels on a spring, scaling
 * up from 85%, and sharpening out of a soft blur (two faint ghost copies that converge onto the word). Cheap:
 * at most three string draws per word, none once the word has landed.
 */
public final class WordReveal {
    private WordReveal() {}

    /** Seconds between words, and how long one word takes to land. */
    public static final float STAGGER = 0.09f, LAND = 0.55f;

    /** Total time until the last word of {@code text} has landed. */
    public static float duration(String text) {
        return words(text).length * STAGGER + LAND;
    }

    private static String[] words(String text) { return text.split(" "); }

    /**
     * Draws {@code text} centred on (cx, y) in the current pose. {@code t} is the time in seconds since the
     * reveal started; {@code alpha} scales everything (for fading the whole line out); {@code rgb} has no alpha.
     */
    public static void draw(GuiGraphics g, Font font, String text, float cx, float y, int rgb, float t, float alpha,
                            boolean shadow) {
        if (alpha < 0.02f || text.isEmpty()) return;
        String[] ws = words(text);
        int space = font.width(" ");
        float x = cx - font.width(text) / 2f;
        for (int i = 0; i < ws.length; i++) {
            String w = ws[i];
            int ww = font.width(w);
            float p = (t - i * STAGGER) / LAND;
            if (p > 0f) {
                float e = Fx.spring(p);
                float a = alpha * Fx.clamp01(p * 2.2f);
                if (a >= 0.02f) {
                    float rise = (1f - e) * 9f;
                    float sc = 0.85f + 0.15f * e;
                    float blur = Math.max(0f, 1f - p * 1.6f) * 3f;
                    g.pose().pushPose();
                    g.pose().translate(x + ww / 2f, y + rise + font.lineHeight / 2f, 0f);
                    g.pose().scale(sc, sc, 1f);
                    int ox = -ww / 2, oy = -font.lineHeight / 2;
                    if (blur > 0.2f && Fx.q > 0) {
                        int ga = argb(a * 0.28f, rgb);
                        if ((ga >>> 24) >= 5) {
                            g.drawString(font, w, Math.round(ox - blur), Math.round(oy + blur * 0.6f), ga, false);
                            g.drawString(font, w, Math.round(ox + blur), Math.round(oy - blur * 0.6f), ga, false);
                        }
                    }
                    int c = argb(a, rgb);
                    if ((c >>> 24) >= 5) g.drawString(font, w, ox, oy, c, shadow);
                    g.pose().popPose();
                }
            }
            x += ww + space;
        }
    }

    private static int argb(float a, int rgb) {
        return ((int) (Fx.clamp01(a) * 255f) << 24) | (rgb & 0xFFFFFF);
    }
}
