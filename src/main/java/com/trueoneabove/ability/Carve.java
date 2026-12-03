package com.trueoneabove.ability;

import com.trueoneabove.Crater;
import com.trueoneabove.Load;
import com.trueoneabove.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Pits and craters for the abilities, hollowed out a little each tick (quietly: the changed sections go to clients in
 * batches, see {@link Crater#setQuiet}). All the abilities' pits share one budget a tick, kept to a few milliseconds.
 */
public final class Carve {
    private Carve() {}

    private static final int BUDGET = Platform.ANDROID ? 700 : 2500;
    private static final long NANOS = Platform.ANDROID ? 4_000_000L : 8_000_000L;
    /** Give up on a pit after this long (its chunks never loaded). */
    private static final int MAX_AGE = 2400;

    /** How deep a pit goes at (dx, dz) from its middle: blocks below the middle's height (0 or less: untouched). */
    @FunctionalInterface
    public interface Depth { int at(int dx, int dz); }

    /** What the floor is lined with, rr = 0 in the middle .. 1 at the edge (null: left as it is). */
    @FunctionalInterface
    public interface Lining { BlockState at(RandomSource r, double rr); }

    public static final Lining SCORCHED = (r, rr) -> {
        float f = r.nextFloat();
        if (rr < 0.3D) return (f < 0.5F ? Blocks.MAGMA_BLOCK : f < 0.8F ? Blocks.BLACKSTONE : Blocks.BASALT).defaultBlockState();
        if (rr < 0.7D) return (f < 0.4F ? Blocks.BLACKSTONE : f < 0.65F ? Blocks.BASALT : f < 0.9F ? Blocks.COBBLED_DEEPSLATE : Blocks.MAGMA_BLOCK).defaultBlockState();
        return f < 0.5F ? null : (f < 0.75F ? Blocks.TUFF : Blocks.COARSE_DIRT).defaultBlockState();
    };

    private static final class Job {
        final ServerLevel level;
        final int cx, cy, cz, r, above;
        /** Depths measured down from each column's own surface (not from cy). */
        final boolean surface;
        final Lining lining;
        final RandomSource rnd;
        /** Columns nearest the middle first: dx, dz, depth, how far above the middle (or the surface) to clear. */
        final int[] cols;
        int next, y = Integer.MIN_VALUE, floor, age;

        Job(ServerLevel level, int cx, int cy, int cz, int r, int above, boolean surface, Lining lining, int[] cols, long seed) {
            this.level = level; this.cx = cx; this.cy = cy; this.cz = cz; this.r = r; this.above = above; this.surface = surface;
            this.lining = lining; this.cols = cols; this.rnd = RandomSource.create(seed);
        }
    }

    private static final List<Job> JOBS = new ArrayList<>();

    /**
     * A pit centred on (x, y, z) reaching r out: each column is cleared from up to {@code above} blocks over y (or the
     * ground, if lower) down to y - depth, and the floor lined.
     */
    public static void pit(ServerLevel level, int x, int y, int z, int r, int above, Depth depth, Lining lining) {
        add(level, x, y, z, r, above, false, depth, null, lining);
    }

    /** A ball of the world erased: everything within r of (x, y, z) that may be broken. */
    public static void sphere(ServerLevel level, int x, int y, int z, int r, Lining lining) {
        add(level, x, y, z, r, 0, false, (dx, dz) -> span(r, dx, dz) + 1, (dx, dz) -> span(r, dx, dz), lining);
    }

    private static int span(int r, int dx, int dz) {
        int k = r * r - dx * dx - dz * dz;
        return k < 0 ? -1 : (int) Math.round(Math.sqrt(k));
    }

    /**
     * A pit cut down from the ground's own surface: each column loses depth blocks below its surface (and whatever
     * stands on it, trees included), so hills and valleys keep their shape, sunk.
     */
    public static void sink(ServerLevel level, int x, int y, int z, int r, Depth depth, Lining lining) {
        add(level, x, y, z, r, 48, true, depth, null, lining);
    }

    private static void add(ServerLevel level, int x, int y, int z, int r, int above, boolean surface, Depth depth, Depth up, Lining lining) {
        List<int[]> list = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                int d = depth.at(dx, dz);
                if (d > 0) list.add(new int[]{dx, dz, d, up != null ? up.at(dx, dz) : above, dx * dx + dz * dz});
            }
        }
        list.sort((a, b) -> Integer.compare(a[4], b[4]));
        int[] cols = new int[list.size() * 4];
        for (int i = 0; i < list.size(); i++) System.arraycopy(list.get(i), 0, cols, i * 4, 4);
        JOBS.add(new Job(level, x, y, z, r, above, surface, lining, cols, BlockPos.asLong(x, y, z)));
    }

    /** A round bowl: depth in the middle, easing to nothing at the edge ((1 - (h/r)^2)^power). */
    public static void bowl(ServerLevel level, int x, int y, int z, int r, int depth, double power, int above, Lining lining) {
        pit(level, x, y, z, r, above, (dx, dz) -> {
            double k = 1.0D - (dx * dx + dz * dz) / (double) (r * r);
            return k <= 0.0D ? 0 : (int) Math.round(depth * Math.pow(k, power));
        }, lining);
    }

    public static boolean busy() { return !JOBS.isEmpty(); }

    public static void tick() {
        if (JOBS.isEmpty()) return;
        long t0 = System.nanoTime();
        int budget = Load.budget(BUDGET);
        Iterator<Job> it = JOBS.iterator();
        while (it.hasNext()) {
            Job j = it.next();
            j.age++;
            if (budget > 0 && System.nanoTime() - t0 < NANOS) budget = step(j, budget, t0);
            if (j.next >= j.cols.length / 4 || j.age > MAX_AGE) it.remove();
        }
    }

    private static int step(Job j, int budget, long t0) {
        ServerLevel level = j.level;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int minY = level.getMinBuildHeight() + 1;
        int n = j.cols.length / 4;
        while (budget > 0 && j.next < n) {
            if ((j.next & 7) == 0 && System.nanoTime() - t0 > NANOS) return budget;
            int x = j.cx + j.cols[j.next * 4], z = j.cz + j.cols[j.next * 4 + 1], d = j.cols[j.next * 4 + 2], up = j.cols[j.next * 4 + 3];
            if (!level.hasChunk(x >> 4, z >> 4)) { j.next++; j.y = Integer.MIN_VALUE; continue; }
            if (j.y == Integer.MIN_VALUE) {
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                if (j.surface) {
                    int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                    j.floor = Math.max(minY, ground - d + 1);
                    j.y = Math.min(top, ground + up);
                } else {
                    j.floor = Math.max(minY, j.cy - d + 1);
                    j.y = Math.min(j.cy + up, top);
                }
                // no walls of water left hanging: a column with fluid in it stays as it is
                boolean wet = false;
                for (int y = j.y; y >= j.floor - 1 && !wet; y--) wet = !level.getFluidState(p.set(x, y, z)).isEmpty();
                if (wet) { j.next++; j.y = Integer.MIN_VALUE; budget--; continue; }
            }
            while (budget > 0 && j.y >= j.floor) {
                p.set(x, j.y, z);
                BlockState st = level.getBlockState(p);
                if (!st.isAir() && Spell.breakable(level, p, st)) {
                    Crater.setQuiet(level, p, Blocks.AIR.defaultBlockState());
                    budget -= 2;
                } else {
                    budget--;
                }
                j.y--;
            }
            if (j.y < j.floor) {
                if (j.lining != null) {
                    p.set(x, j.floor - 1, z);
                    BlockState under = level.getBlockState(p);
                    if (!under.isAir() && Spell.breakable(level, p, under)) {
                        double rr = Math.sqrt(j.cols[j.next * 4] * j.cols[j.next * 4] + j.cols[j.next * 4 + 1] * j.cols[j.next * 4 + 1]) / Math.max(1, j.r);
                        BlockState line = j.lining.at(j.rnd, rr);
                        if (line != null) Crater.setQuiet(level, p, line);
                    }
                }
                j.next++;
                j.y = Integer.MIN_VALUE;
            }
        }
        return budget;
    }

    public static void reset() { JOBS.clear(); }
}
