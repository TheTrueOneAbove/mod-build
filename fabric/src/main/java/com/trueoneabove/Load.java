package com.trueoneabove;

import net.minecraft.server.MinecraftServer;

/**
 * Whether the server is falling behind. When the average tick takes nearly the 50 ms it has, the mod's optional,
 * bulk work gives way: the Wonderland spawn multiplier pauses, craters and cuts shrink their per-tick block budget,
 * and far-away Wonderland mobs are put to sleep from closer in. It lets go again once the server has caught up.
 * Needs {@code adaptiveLoad} (on by default).
 */
public final class Load {
    private Load() {}

    private static volatile boolean stressed;

    /** Called once a second from the server tick. */
    public static void refresh(MinecraftServer server) {
        boolean on;
        try { on = TOAServerConfig.ADAPTIVE_LOAD.get(); } catch (RuntimeException e) { on = false; }
        if (!on) { stressed = false; return; }
        double ms = server.getAverageTickTimeNanos() / 1.0E6D;
        // a gap between the two limits so it doesn't flicker
        stressed = stressed ? ms > 41.0D : ms > 47.0D;
    }

    public static boolean stressed() { return stressed; }

    /** A per-tick budget, cut to a third while the server is behind. */
    public static int budget(int normal) { return stressed ? Math.max(40, normal / 3) : normal; }

    public static void reset() { stressed = false; }
}
