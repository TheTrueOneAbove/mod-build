package com.trueoneabove;

import java.io.File;

/** What we're running on (server-safe: no client classes). */
public final class Platform {
    private Platform() {}

    /**
     * Android (Pojav, Zalith, DroidBridge and the like). There the built-in server shares the phone's CPU with
     * the render thread (and Distant Horizons), so the heavy world edits and crowds get smaller budgets.
     */
    public static final boolean ANDROID = new File("/system/build.prop").exists()
            || System.getenv("ANDROID_ROOT") != null || System.getenv("POJAV_RENDERER") != null;
}
