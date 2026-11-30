package com.trueoneabove.compat;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Method;

/**
 * Plays nicely with Distant Horizons (if installed), through DH's public API only, by reflection: no compile-time
 * dependency, and nothing happens without DH. Every change is an API override that lives in memory; DH's own
 * config file is never touched, and each override is cleared (back to the player's own DH settings) as soon as
 * it isn't needed.
 *
 * What it does (each part can be switched off in trueoneabove-client.toml):
 *  - Phones: DH gets fewer worker threads and only part of each thread's time, so the integrated server and
 *    the render thread keep their cores. DH's default on an 8-core phone is 4 threads at 100%.
 *  - Wonderland: no new LOD generation in wonderland.jar's ~45 small dimensions. Already generated LODs still
 *    draw. Generating LODs there is the single biggest CPU cost of hopping through rifts, and the
 *    tiny maze/hallway dimensions gain almost nothing from distant terrain.
 *  - Heavy moments: while a universe cut is carving, a black hole is tearing up the ground or the Will is
 *    reshaping chunks, DH's threads back off to 15% of their time. Those moments change thousands of
 *    blocks a second, and DH would otherwise re-build the LODs of every touched chunk at the same time.
 */
public final class DistantHorizonsCompat {
    private DistantHorizonsCompat() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final String WHO = "TheTrueOneAbove";

    public static final boolean PRESENT = ModList.get() != null && ModList.get().isLoaded("distanthorizons");

    /** Until when (ms) the mod is doing heavy world edits. Written from the server thread, read on the client. */
    private static volatile long busyUntilMs;

    private static boolean ready, failed;
    private static Method setValue, clearValue, getMin, getMax;
    private static Object threadCount, runtimeRatio, generatorPlan, planDisabled;

    /** Last values we applied (null = not overriding), so DH is only told about changes. */
    private static Object appliedThreads, appliedRatio, appliedPlan;
    private static boolean appliedAny;
    /** DH settings that refused an override: never asked again. */
    private static final java.util.Set<Object> REFUSED = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** The mod is about to edit a lot of blocks for about {@code ticks} ticks: let DH back off meanwhile. */
    public static void busy(int ticks) {
        if (!PRESENT) return;
        long until = System.currentTimeMillis() + ticks * 50L;
        if (until > busyUntilMs) busyUntilMs = until;
    }

    public static boolean isBusy() { return System.currentTimeMillis() < busyUntilMs; }

    private static boolean init() {
        if (ready) return true;
        if (failed || !PRESENT) return false;
        try {
            Object configs = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed").getField("configs").get(null);
            if (configs == null) return false; // DH hasn't finished starting; try again next tick
            Class<?> iConfig = Class.forName("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig");
            Class<?> iThreads = Class.forName("com.seibel.distanthorizons.api.interfaces.config.client.IDhApiMultiThreadingConfig");
            Class<?> iWorldGen = Class.forName("com.seibel.distanthorizons.api.interfaces.config.both.IDhApiWorldGenerationConfig");
            Class<?> iValue = Class.forName("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue");
            Object mt = iConfig.getMethod("multiThreading").invoke(configs);
            Object wg = iConfig.getMethod("worldGenerator").invoke(configs);
            threadCount = iThreads.getMethod("threadCount").invoke(mt);
            runtimeRatio = iThreads.getMethod("threadRuntimeRatio").invoke(mt);
            generatorPlan = iWorldGen.getMethod("GeneratorPlan").invoke(wg);
            setValue = iValue.getMethod("setValue", Object.class, String.class);
            clearValue = iValue.getMethod("clearValue");
            getMin = iValue.getMethod("getMinValue");
            getMax = iValue.getMethod("getMaxValue");
            @SuppressWarnings({"unchecked", "rawtypes"})
            Object disabled = Enum.valueOf((Class) Class.forName(
                    "com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiGeneratorPlan"), "DISABLED");
            planDisabled = disabled;
            ready = true;
            LOG.info("TheTrueOneAbove: Distant Horizons found, tuning it through its API");
        } catch (Throwable t) {
            failed = true;
            LOG.warn("TheTrueOneAbove: couldn't hook into Distant Horizons' API ({}); leaving DH alone", t.toString());
        }
        return ready;
    }

    /**
     * Called once a client tick.
     * @param enabled     the integration is switched on
     * @param phone       running on a phone
     * @param phoneThreads DH worker threads on phones (0 = leave DH's choice)
     * @param phoneCpu    share of each DH thread's time on phones (1 = leave DH's choice)
     * @param inWonderland the player is in a wonderland.jar dimension
     * @param wonderGen   generate new LODs in Wonderland anyway
     * @param yield       back off during heavy edits
     */
    public static void tick(boolean enabled, boolean phone, int phoneThreads, double phoneCpu,
                            boolean inWonderland, boolean wonderGen, boolean yield) {
        if (!PRESENT || !init()) return;
        if (!enabled) {
            if (appliedAny) clearAll();
            return;
        }
        Integer threads = phone && phoneThreads > 0 ? phoneThreads : null;
        Double ratio = yield && isBusy() ? Double.valueOf(0.15D)
                : phone && phoneCpu < 0.999D ? Double.valueOf(phoneCpu) : null;
        Object plan = inWonderland && !wonderGen ? planDisabled : null;
        appliedThreads = apply(threadCount, appliedThreads, threads == null ? null : clampInt(threads));
        appliedRatio = apply(runtimeRatio, appliedRatio, ratio);
        appliedPlan = apply(generatorPlan, appliedPlan, plan);
        appliedAny = appliedThreads != null || appliedRatio != null || appliedPlan != null;
    }

    private static Integer clampInt(int v) {
        try {
            Object lo = getMin.invoke(threadCount), hi = getMax.invoke(threadCount);
            if (lo instanceof Integer l && v < l) v = l;
            if (hi instanceof Integer h && v > h) v = h;
        } catch (Throwable ignored) {
            // keep v
        }
        return v;
    }

    /** Sets or clears one DH config override, only when it changes. Returns what is now applied. */
    private static Object apply(Object value, Object current, Object wanted) {
        if (wanted == null ? current == null : wanted.equals(current)) return current;
        if (REFUSED.contains(value)) return null;
        try {
            if (wanted == null) {
                clearValue.invoke(value);
            } else if (!(Boolean) setValue.invoke(value, wanted, WHO)) {
                REFUSED.add(value); // DH doesn't let the API change this one
                return null;
            }
            return wanted;
        } catch (Throwable t) {
            REFUSED.add(value);
            LOG.warn("TheTrueOneAbove: Distant Horizons rejected a setting ({})", t.toString());
            return null;
        }
    }

    /** Leaving a world: stop the per-world overrides (Wonderland generation, backing off). */
    public static void leaveWorld() {
        busyUntilMs = 0L;
        if (!ready) return;
        appliedPlan = apply(generatorPlan, appliedPlan, null);
        appliedRatio = apply(runtimeRatio, appliedRatio, null);
        appliedAny = appliedThreads != null;
    }

    /** Gives every setting back to the player (also on world exit). */
    public static void clearAll() {
        if (!ready) return;
        appliedThreads = apply(threadCount, appliedThreads, null);
        appliedRatio = apply(runtimeRatio, appliedRatio, null);
        appliedPlan = apply(generatorPlan, appliedPlan, null);
        appliedAny = false;
    }
}
