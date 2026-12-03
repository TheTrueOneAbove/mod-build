package com.trueoneabove;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * The crater the Gate of Babylon's last sword leaves where it strikes: a bowl blasted into the ground, lined with
 * scorched blackstone and basalt, glowing magma at the bottom and flecks of gilded blackstone; a rim of thrown-up
 * earth around it, scorched ground, and cracks running out from the edge.
 *
 * Carved a few hundred blocks a tick at most (fewer on phones, and never more than a few milliseconds of the
 * tick), from the middle outwards, so it opens up under the dust. A sample of what is blown out goes to nearby
 * players to fly as debris. Unbreakable blocks, anything with a block entity (chests, spawners...), columns with
 * water or lava in them, and the monolith are left alone. Turned off by gateCrater=false in the common config.
 */
public final class Crater {
    private Crater() {}

    public static final int RADIUS = Platform.ANDROID ? 11 : 14;
    public static final int DEPTH = Platform.ANDROID ? 6 : 7;
    /** Blocks changed per tick at most, and how much of a tick that may take. */
    private static final int BUDGET = Platform.ANDROID ? 160 : 450;
    private static final long NANOS = Platform.ANDROID ? 3_000_000L : 6_000_000L;
    /** Width of the thrown-up rim; how far above the rim the bowl is cleared (trees, hillsides). */
    private static final int RIM = 4, ABOVE = 24;
    /** Send to clients, keep exact shapes (no neighbour reactions: nothing pops off or starts falling), no drops. */
    private static final int FLAGS = 2 | 16 | 32;

    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("trueoneabove_crater", Comparator.comparingLong(ChunkPos::toLong), 300);

    /** The columns of the bowl and its rim, nearest the middle first. */
    private static final int[] DX, DZ;

    static {
        int reach = RADIUS + RIM;
        List<int[]> cols = new ArrayList<>();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx * dx + dz * dz <= reach * reach) cols.add(new int[]{dx, dz, dx * dx + dz * dz});
            }
        }
        cols.sort(Comparator.comparingInt(c -> c[2]));
        DX = new int[cols.size()];
        DZ = new int[cols.size()];
        for (int i = 0; i < cols.size(); i++) { DX[i] = cols.get(i)[0]; DZ[i] = cols.get(i)[1]; }
    }

    private static final class Job {
        final ServerLevel level;
        final int cx, cy, cz, r, depth;
        final RandomSource rnd;
        int next, stage, carved, lined, age;
        final long[] ejectPos = new long[48];
        final int[] ejectState = new int[48];
        int ejectN;

        Job(ServerLevel level, int cx, int cy, int cz, long seed, int r) {
            this.level = level; this.cx = cx; this.cy = cy; this.cz = cz;
            this.r = r; this.depth = Math.max(3, Math.round(DEPTH * (float) r / RADIUS));
            this.rnd = RandomSource.create(seed);
        }
    }

    private static final List<Job> JOBS = new ArrayList<>();

    /** A crater centred on (x, z) whose rim is level with y (the top of the ground there). */
    public static void start(ServerLevel level, int x, int y, int z, long seed) { start(level, x, y, z, seed, RADIUS); }

    /** A smaller crater (the two flanking swords). */
    public static void start(ServerLevel level, int x, int y, int z, long seed, int radius) {
        Job j = new Job(level, x, y, z, seed, Math.min(radius, RADIUS));
        int chunks = ((RADIUS + RIM + 16) >> 4) + 1;
        ChunkPos c = new ChunkPos(x >> 4, z >> 4);
        level.getChunkSource().addRegionTicket(TICKET, c, chunks, c);
        com.trueoneabove.compat.DistantHorizonsCompat.busy(80);
        JOBS.add(j);
    }

    public static void tick() {
        if (JOBS.isEmpty()) return;
        long t0 = System.nanoTime();
        int budget = BUDGET;
        Iterator<Job> it = JOBS.iterator();
        while (it.hasNext()) {
            Job j = it.next();
            j.age++;
            if (budget > 0 && System.nanoTime() - t0 < NANOS) budget = step(j, budget, t0);
            flushEject(j);
            if (j.stage >= 2 || j.age > 600) {
                it.remove();
                if (j == smokeJob) checkSmoke(j);
            }
        }
    }

    public static void reset() {
        JOBS.clear();
        smokeJob = null;
        smokeState = 0;
        smokeReport = "";
    }

    // ------------------------------------------------------------------ carving

    private static int step(Job j, int budget, long t0) {
        ServerLevel level = j.level;
        while (j.stage == 0 && j.next < DX.length && budget > 0) {
            if ((j.next & 7) == 0 && System.nanoTime() - t0 > NANOS) return budget;
            int dx = DX[j.next], dz = DZ[j.next];
            int x = j.cx + dx, z = j.cz + dz;
            // the ticket is still loading this chunk: carry on next tick
            if (!level.hasChunk(x >> 4, z >> 4)) return budget;
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > j.r + RIM) { j.next++; continue; }
            budget -= d <= j.r ? bowl(j, x, z, d / j.r) : rim(j, x, z, (d - j.r) / RIM);
            j.next++;
        }
        if (j.stage == 0 && j.next >= DX.length) j.stage = 1;
        if (j.stage == 1 && budget > 0) {
            budget -= cracks(j);
            j.stage = 2;
        }
        return budget;
    }

    private static boolean breakable(ServerLevel level, BlockPos p, BlockState st) {
        return !st.hasBlockEntity() && st.getFluidState().isEmpty() && st.getDestroySpeed(level, p) >= 0.0F
                && !Monolith.protects(level, p);
    }

    /** One column of the bowl: everything from the bowl's floor up is blown out, the floor is scorched. */
    private static int bowl(Job j, int x, int z, double rr) {
        ServerLevel level = j.level;
        int floor = j.cy - (int) Math.round(j.depth * (1.0D - rr * rr));
        int top = Math.min(j.cy + ABOVE, Math.max(j.cy, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z)));
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // no walls of water left hanging in the air: columns with any fluid in them stay as they are
        for (int y = top; y >= floor - 2; y--) {
            if (!level.getFluidState(p.set(x, y, z)).isEmpty()) return 1;
        }
        int changed = 0;
        for (int y = top; y >= floor; y--) {
            p.set(x, y, z);
            BlockState st = level.getBlockState(p);
            if (st.isAir() || !breakable(level, p, st)) continue;
            level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
            changed++;
            j.carved++;
            eject(j, p, st);
        }
        p.set(x, floor - 1, z);
        BlockState under = level.getBlockState(p);
        if (!under.isAir() && breakable(level, p, under)) {
            level.setBlock(p, lining(j.rnd, rr), FLAGS);
            changed++;
            j.lined++;
        }
        if (rr < 0.32D) {
            // a second layer under the middle: it glows from below
            p.set(x, floor - 2, z);
            BlockState deeper = level.getBlockState(p);
            if (!deeper.isAir() && breakable(level, p, deeper)) {
                level.setBlock(p, (j.rnd.nextFloat() < 0.7F ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState(), FLAGS);
                changed++;
            }
        }
        return Math.max(1, changed);
    }

    private static BlockState lining(RandomSource r, double rr) {
        float f = r.nextFloat();
        Block b;
        if (rr < 0.3D) {
            b = f < 0.55F ? Blocks.MAGMA_BLOCK : f < 0.72F ? Blocks.GILDED_BLACKSTONE : Blocks.BLACKSTONE;
        } else if (rr < 0.68D) {
            b = f < 0.38F ? Blocks.BLACKSTONE : f < 0.62F ? Blocks.BASALT : f < 0.82F ? Blocks.COBBLED_DEEPSLATE
                    : f < 0.93F ? Blocks.MAGMA_BLOCK : Blocks.GILDED_BLACKSTONE;
        } else {
            b = f < 0.35F ? Blocks.COBBLED_DEEPSLATE : f < 0.58F ? Blocks.TUFF : f < 0.82F ? Blocks.COARSE_DIRT : Blocks.BLACKSTONE;
        }
        return b.defaultBlockState();
    }

    /** One column of the rim: earth thrown up into a lip, the ground around it scorched. */
    private static int rim(Job j, int x, int z, double t) {
        ServerLevel level = j.level;
        int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, sy - 1, z);
        BlockState ground = level.getBlockState(p);
        // not on water, and not on top of a tree trunk
        if (!ground.getFluidState().isEmpty() || ground.is(BlockTags.LOGS) || ground.isAir()) return 1;
        int changed = 0;
        if (ground.is(BlockTags.DIRT) && j.rnd.nextFloat() < 0.8F * (1.0F - (float) t) && breakable(level, p, ground)) {
            level.setBlock(p, Blocks.COARSE_DIRT.defaultBlockState(), FLAGS);
            changed++;
        }
        int h = (int) Math.round(2.6D * Math.pow(1.0D - t, 1.6D) + (j.rnd.nextFloat() - 0.5F) * 0.9F);
        for (int k = 0; k < h; k++) {
            p.set(x, sy + k, z);
            BlockState st = level.getBlockState(p);
            if (!st.isAir() && !(st.canBeReplaced() && st.getFluidState().isEmpty())) break;
            if (Monolith.protects(level, p)) break;
            float f = j.rnd.nextFloat();
            Block b = f < 0.4F ? Blocks.COARSE_DIRT : f < 0.65F ? Blocks.COBBLED_DEEPSLATE : f < 0.85F ? Blocks.TUFF : Blocks.BLACKSTONE;
            level.setBlock(p, b.defaultBlockState(), FLAGS);
            changed++;
        }
        return Math.max(1, changed);
    }

    /** Cracks running out from the rim, glowing at the bottom here and there. */
    private static int cracks(Job j) {
        int n = Platform.ANDROID ? 5 : 7, changed = 0;
        for (int i = 0; i < n; i++) {
            double a = (i + j.rnd.nextDouble() * 0.6D) * Math.PI * 2.0D / n;
            double ca = Math.cos(a), sa = Math.sin(a), wob = j.rnd.nextDouble() * 10.0D;
            int len = 7 + j.rnd.nextInt(7);
            for (int s = 0; s <= len; s++) {
                double d = j.r - 1 + s, off = Math.sin(s * 0.7D + wob) * 0.9D;
                int x = j.cx + (int) Math.round(ca * d - sa * off), z = j.cz + (int) Math.round(sa * d + ca * off);
                int deep = Math.max(1, (int) Math.round(3.5D * (1.0D - s / (double) (len + 1))));
                changed += crack(j, x, z, deep);
            }
        }
        return changed;
    }

    private static int crack(Job j, int x, int z, int deep) {
        ServerLevel level = j.level;
        if (!level.hasChunk(x >> 4, z >> 4)) return 0;
        int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, sy, z);
        BlockState plant = level.getBlockState(p);
        int changed = 0;
        if (!plant.isAir() && plant.canBeReplaced() && plant.getFluidState().isEmpty() && breakable(level, p, plant)) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
            changed++;
        }
        for (int k = 1; k <= deep + 1; k++) {
            p.set(x, sy - k, z);
            if (!level.getFluidState(p).isEmpty()) return changed;
        }
        for (int k = 1; k <= deep; k++) {
            p.set(x, sy - k, z);
            BlockState st = level.getBlockState(p);
            if (st.isAir() || !breakable(level, p, st) || st.is(BlockTags.LOGS)) continue;
            level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
            changed++;
        }
        p.set(x, sy - deep - 1, z);
        BlockState bottom = level.getBlockState(p);
        if (!bottom.isAir() && breakable(level, p, bottom)) {
            level.setBlock(p, (j.rnd.nextFloat() < 0.35F ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState(), FLAGS);
            changed++;
        }
        return changed;
    }

    // ------------------------------------------------------------------ debris for the clients

    private static void eject(Job j, BlockPos p, BlockState st) {
        if (j.ejectN >= j.ejectPos.length || j.rnd.nextInt(5) != 0) return;
        j.ejectPos[j.ejectN] = p.asLong();
        j.ejectState[j.ejectN] = Block.getId(st);
        j.ejectN++;
    }

    private static void flushEject(Job j) {
        if (j.ejectN == 0) return;
        final long[] pos = Arrays.copyOf(j.ejectPos, j.ejectN);
        final int[] st = Arrays.copyOf(j.ejectState, j.ejectN);
        j.ejectN = 0;
        final double x = j.cx + 0.5D, y = j.cy + 0.5D, z = j.cz + 0.5D;
        // a negative capture radius means "thrown out", not "pulled in"
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                x, y, z, 200.0D, j.level.dimension())), new Packets.Debris(x, y, z, -1.0F, pos, st));
    }

    // ------------------------------------------------------------------ CI smoke test

    public static int smokeState;
    public static String smokeReport = "";
    private static Job smokeJob;

    /** TOA_SMOKE: blast a crater into dry ground away from spawn and check it afterwards. */
    public static void startSmoke(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos spawn = level.getSharedSpawnPos();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 25; i++) {
            int x = spawn.getX() + 240 + (i % 5) * 40, z = spawn.getZ() + 240 + (i / 5) * 40;
            level.getChunk(x >> 4, z >> 4);
            int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
            if (!level.getFluidState(p.set(x, y, z)).isEmpty() || !level.getFluidState(p.set(x, y + 1, z)).isEmpty()) continue;
            if (!level.getBlockState(p.set(x, y - 1, z)).blocksMotion()) continue;
            start(level, x, y, z, 1234L + i);
            smokeJob = JOBS.get(JOBS.size() - 1);
            smokeState = 1;
            return;
        }
        smokeState = 3;
        smokeReport = "no dry ground found";
    }

    private static void checkSmoke(Job j) {
        smokeJob = null;
        BlockPos floor = new BlockPos(j.cx, j.cy - j.depth, j.cz);
        boolean hollow = j.level.getBlockState(floor).isAir() && j.level.getBlockState(floor.above(j.depth - 1)).isAir();
        boolean ok = j.stage >= 2 && hollow && j.carved > 300 && j.lined > 60;
        smokeState = ok ? 2 : 3;
        smokeReport = "carved=" + j.carved + " lined=" + j.lined + " hollow=" + hollow + " at " + j.cx + "," + j.cy + "," + j.cz
                + " lining=" + j.level.getBlockState(floor.below()).getBlock() + " ticks=" + j.age;
    }
}
