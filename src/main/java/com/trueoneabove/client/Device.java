package com.trueoneabove.client;

import com.mojang.blaze3d.platform.GlUtil;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.util.Locale;

/**
 * What we're running on, and an adaptive effects-quality cap.
 *
 * Phones (Galaxy S25 with the Snapdragon 8 Elite / Adreno 830, via Pojav, Zalith, Mojo or similar launchers) are
 * fast but tile-based and thermally limited: big translucent quads cost fill rate at 1440p, and a phone that
 * holds 60 fps cold drops when it heats up. So on Android / Adreno:
 *  - effects default to Medium, menu blur defaults off (see TOAConfig);
 *  - large effects drop detail with distance sooner ({@link #lodScale});
 *  - the quality cap follows the frame rate: down a step when FPS stays under 45, back up when it stays
 *    above 58. Desktops keep the cap too, but with a lower bar (30 fps), so it only kicks in on real stutter.
 */
public final class Device {
    private Device() {}

    /** Android (any launcher). */
    public static final boolean ANDROID = new File("/system/build.prop").exists()
            || System.getenv("ANDROID_ROOT") != null || System.getenv("POJAV_RENDERER") != null;

    private static String renderer = "";
    private static boolean probed;
    private static boolean adreno, elite;

    private static int cap = 2, low, high, lastTick;

    private static void probe() {
        if (probed) return;
        probed = true;
        try {
            renderer = String.valueOf(GlUtil.getRenderer()).toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            renderer = "";
        }
        // Adreno through Mesa/Turnip/Zink or GL4ES; the 8 Elite's GPU is the Adreno 830
        adreno = renderer.contains("adreno") || renderer.contains("turnip") || renderer.contains("freedreno");
        elite = renderer.contains("830");
    }

    public static boolean phone() { probe(); return ANDROID || adreno; }

    /** Snapdragon 8 Elite (Galaxy S25 series). */
    public static boolean snapdragon8Elite() { probe(); return elite; }

    /** Highest effects quality allowed right now (0..2). */
    public static int cap() { return cap; }

    /** Multiplier for effect culling distances: phones fade big effects out sooner. */
    public static float lodScale() { return phone() ? 0.75f : 1f; }

    /** Call once per client tick. Checks the frame rate once a second. */
    public static void tick(int clientTick) {
        if (clientTick - lastTick < 20 && clientTick >= lastTick) return;
        lastTick = clientTick;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        int fps = mc.getFps();
        boolean mobile = phone();
        int bad = mobile ? 45 : 30, good = mobile ? 58 : 50;
        // a capped frame rate (vsync / max fps below the target) isn't a sign of trouble
        int limit = mc.options.framerateLimit().get();
        if (limit < 260) good = Math.min(good, limit - 2);
        if (fps < bad) { low++; high = 0; } else if (fps >= good) { high++; low = 0; } else { low = 0; high = 0; }
        if (low >= 3 && cap > 0) { cap--; low = 0; }
        if (high >= 8 && cap < 2) { cap++; high = 0; }
    }
}
