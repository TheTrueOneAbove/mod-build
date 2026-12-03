package com.trueoneabove;

import com.mojang.logging.LogUtils;

/**
 * A tiny built-in profiler: how many milliseconds each part of the mod costs per server tick or client frame.
 * Two System.nanoTime() calls per measured section, nothing else. Each counter is written by one thread only.
 * /trueoneabove perf prints the averages and 10-second peaks; when the mod's total stays over budget, one line
 * goes to latest.log (at most once a minute), so a log alone shows where the time went.
 */
public final class Perf {
    public static final Perf SERVER = new Perf("server", "tick", 4.0D);
    public static final Perf CLIENT_TICK = new Perf("client", "tick", 3.0D);
    public static final Perf CLIENT_FRAME = new Perf("client", "frame", 6.0D);

    // server sections
    public static final int S_PLAYERS = SERVER.slot("player powers"), S_TETO = SERVER.slot("teto curse"),
            S_WONDER_AI = SERVER.slot("wonderland optimizer"), S_HOLES = SERVER.slot("rifts / black holes"),
            S_WILL = SERVER.slot("the Will"), S_CUTS = SERVER.slot("universe cuts"), S_MONOLITH = SERVER.slot("monolith"),
            S_DOMAIN = SERVER.slot("domain"), S_SPAWNS = SERVER.slot("wonderland spawns"), S_GATE = SERVER.slot("gate of babylon"),
            S_CRATER = SERVER.slot("gate craters"), S_FREEZE = SERVER.slot("freeze");
    // client sections
    public static final int C_TICK = CLIENT_TICK.slot("client tick (all)"), C_GATE = CLIENT_TICK.slot("gate simulation"),
            C_SIM = CLIENT_TICK.slot("gate: simulate()"), C_CTRL = CLIENT_TICK.slot("gate: camera / caster");
    public static final int F_EFFECTS = CLIENT_FRAME.slot("world effects"), F_FILM = CLIENT_FRAME.slot("gate film grade"),
            F_GATE = CLIENT_FRAME.slot("gate: build"), F_FLUSH = CLIENT_FRAME.slot("effects: draw / flush"),
            F_HOLES = CLIENT_FRAME.slot("black holes");

    private static final int MAX = 16;
    private final String side, unit;
    private final double warnMs;
    private final String[] names = new String[MAX];
    private int count;
    private final long[] cur = new long[MAX];
    private final double[] avg = new double[MAX], peak = new double[MAX], lastPeak = new double[MAX];
    private double total, totalPeak, totalLastPeak;
    private long windowStart, lastWarn;
    private boolean seen;

    private Perf(String side, String unit, double warnMs) {
        this.side = side; this.unit = unit; this.warnMs = warnMs;
    }

    private int slot(String name) {
        names[count] = name;
        return count++;
    }

    /** Adds the time since {@code startNanos} to a section. */
    public void add(int slot, long startNanos) {
        cur[slot] += System.nanoTime() - startNanos;
    }

    /** Closes one tick / frame: folds this period into the averages (over ~5 s) and the 10-second peaks. */
    public void end() {
        double sum = 0.0D;
        for (int i = 0; i < count; i++) {
            double ms = cur[i] / 1.0E6D;
            cur[i] = 0L;
            avg[i] += (ms - avg[i]) * 0.01D;
            if (ms > peak[i]) peak[i] = ms;
            sum += ms;
        }
        if (sum > 0.0D) seen = true;
        total += (sum - total) * 0.01D;
        if (sum > totalPeak) totalPeak = sum;
        long now = System.currentTimeMillis();
        if (now - windowStart > 10_000L) {
            System.arraycopy(peak, 0, lastPeak, 0, count);
            java.util.Arrays.fill(peak, 0.0D);
            totalLastPeak = totalPeak;
            totalPeak = 0.0D;
            windowStart = now;
        }
        if (total > warnMs && now - lastWarn > 60_000L) {
            lastWarn = now;
            LogUtils.getLogger().warn("TheTrueOneAbove perf: {}", report());
        }
    }

    public boolean hasData() { return seen; }

    /** e.g. "server, ms per tick (avg / 10 s peak): total 0.42 / 1.90 | universe cuts 0.30 / 1.70 | ..." */
    public String report() {
        StringBuilder sb = new StringBuilder();
        sb.append(side).append(", ms per ").append(unit).append(" (avg / 10 s peak): total ")
                .append(String.format(java.util.Locale.ROOT, "%.2f / %.2f", total, Math.max(totalPeak, totalLastPeak)));
        for (int i = 0; i < count; i++) {
            double p = Math.max(peak[i], lastPeak[i]);
            if (avg[i] < 0.005D && p < 0.05D) continue;
            sb.append(" | ").append(names[i]).append(' ')
                    .append(String.format(java.util.Locale.ROOT, "%.2f / %.2f", avg[i], p));
        }
        return sb.toString();
    }
}
