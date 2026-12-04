package com.trueoneabove;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the Gate of Babylon's giant swords do to the ground.
 *
 * <ul>
 * <li>Craters: a bowl blasted into the ground, lined with scorched blackstone and basalt, glowing magma at the
 * bottom and flecks of gilded blackstone; a rim of thrown-up earth, a wide ring of scorched ground beyond it, and
 * cracks running out from the edge. The last sword's crater is huge; the two flanking swords' are smaller.</li>
 * <li>The rift: a chasm torn across the strike, at right angles to the line from the caster, deepest in the middle
 * and glowing at the bottom (after the God Wand mod's fissure, MIT).</li>
 * <li>Thrown blocks (real falling blocks flung out of the blast) and small pits where the rain of swords lands.</li>
 * </ul>
 *
 * Carved a few hundred blocks a tick at most (fewer on phones, and never more than a few milliseconds of the
 * tick), from the middle outwards, so it opens up under the dust. A sample of what is blown out goes to nearby
 * players to fly as debris. Unbreakable blocks, anything with a block entity (chests, spawners...), columns with
 * water or lava in them, and the monolith are left alone. Turned off by gateCrater=false in the common config.
 */
public final class Crater {
    private Crater() {}

    /** The small crater (the CI smoke test, and the size the damage is measured against). */
    public static final int RADIUS = Platform.ANDROID ? 11 : 14;
    public static final int DEPTH = Platform.ANDROID ? 6 : 7;
    /** The last sword's crater, the flanking swords' craters, and the length of the rift. */
    public static final int BIG = Platform.ANDROID ? 24 : 38;
    public static final int FLANK = Platform.ANDROID ? 16 : 26;
    public static final int RIFT_LENGTH = Platform.ANDROID ? 96 : 160;
    /** How far past the crater the ground is scorched (times the radius). */
    public static final double SCORCH = 1.7D;
    /** Blocks changed per tick at most, and how much of a tick that may take. */
    private static final int BUDGET = Platform.ANDROID ? 220 : 900;
    private static final long NANOS = Platform.ANDROID ? 3_000_000L : 6_000_000L;
    /** How far above the rim the bowl is cleared (trees, hillsides). */
    private static final int ABOVE = 24;
    /** Give up on a job after this many ticks (a chunk that never loads). */
    private static final int MAX_AGE = 2400;
    /** Send to clients, keep exact shapes (no neighbour reactions: nothing pops off or starts falling), no drops. */
    /**
     * Set quietly: no block-by-block updates to clients (each one makes the client relight and re-mesh as it comes,
     * thousands a second). The changed sections go to the players watching them every few ticks, one packet each:
     * see {@link #flushChunks}.
     */
    private static final int FLAGS = 16 | 32;
    /** Ticks between sending what has changed. */
    private static final int RESEND = Platform.ANDROID ? 10 : 6;
    /** Per level: the changed blocks of each 16x16x16 section (section key -> relative positions). */
    private static final Map<ServerLevel, it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<it.unimi.dsi.fastutil.shorts.ShortOpenHashSet>> DIRTY = new HashMap<>();
    /** Chunks sent lately, whose light is sent once more when the lighting thread has caught up. */
    private static final Map<ServerLevel, it.unimi.dsi.fastutil.longs.LongOpenHashSet> RELIGHT = new HashMap<>();
    private static int resendClock, relightAge;

    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("trueoneabove_crater", Comparator.comparingLong(ChunkPos::toLong), MAX_AGE);

    /** Columns within a reach, nearest the middle first: dx, dz pairs. */
    private static final Map<Integer, int[]> COLS = new HashMap<>();

    private static int[] cols(int reach) {
        return COLS.computeIfAbsent(reach, rr -> {
            List<int[]> cs = new ArrayList<>();
            for (int dx = -rr; dx <= rr; dx++) {
                for (int dz = -rr; dz <= rr; dz++) {
                    if (dx * dx + dz * dz <= rr * rr) cs.add(new int[]{dx, dz, dx * dx + dz * dz});
                }
            }
            cs.sort(Comparator.comparingInt(c -> c[2]));
            int[] out = new int[cs.size() * 2];
            for (int i = 0; i < cs.size(); i++) { out[i * 2] = cs.get(i)[0]; out[i * 2 + 1] = cs.get(i)[1]; }
            return out;
        });
    }

    /** How deep a crater of radius r goes in the middle. */
    public static int depthFor(int r) { return Math.max(3, Math.round(DEPTH * (float) r / RADIUS)); }

    private static final class Job {
        final ServerLevel level;
        final boolean rift;
        final int cx, cy, cz, r, depth, rim, scorch;
        final int[] cols;
        /** The rift's columns (x, z, depth below cy, how far off its middle line in 1/100ths). */
        int[] rx, rz, rd, rl;
        final RandomSource rnd;
        int next, stage, carved, lined, scorched, age;
        /** The chunks it holds loaded (each with its own ticket, as ChunkPos longs). */
        long[] tickets;
        final long[] ejectPos = new long[48];
        final int[] ejectState = new int[48];
        int ejectN;

        Job(ServerLevel level, int cx, int cy, int cz, long seed, int r, boolean rift) {
            this.level = level; this.cx = cx; this.cy = cy; this.cz = cz; this.rift = rift;
            this.r = r;
            this.depth = depthFor(r);
            this.rim = Math.max(4, r / 6);
            this.scorch = r > RADIUS ? (int) Math.round(r * SCORCH) : 0;
            this.cols = rift ? new int[0] : cols(Math.max(scorch, r + rim));
            this.rnd = RandomSource.create(seed);
        }
    }

    private static final List<Job> JOBS = new ArrayList<>();

    /**
     * Holds every chunk the job touches loaded, and only those: each at the plain loaded level (no entity or block
     * ticking spreading out round it, which on a phone means hundreds of chunks of mobs waking up).
     */
    private static void ticket(Job j, long[] chunks) {
        j.tickets = chunks;
        for (long c : chunks) {
            ChunkPos cp = new ChunkPos(c);
            j.level.getChunkSource().addRegionTicket(TICKET, cp, 0, cp);
        }
        com.trueoneabove.compat.DistantHorizonsCompat.busy(120);
    }

    /** The chunks within {@code reach} of (x, z). */
    private static long[] chunksRound(int x, int z, int reach) {
        it.unimi.dsi.fastutil.longs.LongArrayList out = new it.unimi.dsi.fastutil.longs.LongArrayList();
        int c0x = (x - reach) >> 4, c1x = (x + reach) >> 4, c0z = (z - reach) >> 4, c1z = (z + reach) >> 4;
        for (int cx = c0x; cx <= c1x; cx++) {
            for (int cz = c0z; cz <= c1z; cz++) {
                // nearest point of the chunk to the centre
                int nx = Mth.clamp(x, cx << 4, (cx << 4) + 15), nz = Mth.clamp(z, cz << 4, (cz << 4) + 15);
                if ((long) (nx - x) * (nx - x) + (long) (nz - z) * (nz - z) <= (long) reach * reach) out.add(ChunkPos.asLong(cx, cz));
            }
        }
        return out.toLongArray();
    }

    /**
     * A finished job lets its chunks go at once (instead of when the tickets time out), except those another job
     * still holds: chunks out of everyone's view then unload and save, and Distant Horizons rebuilds their distant
     * terrain from the save, crater and all.
     */
    private static void release(Job j) {
        if (j.tickets == null) return;
        for (long c : j.tickets) {
            boolean shared = false;
            for (Job o : JOBS) {
                if (o == j || o.level != j.level || o.tickets == null) continue;
                for (long d : o.tickets) if (d == c) { shared = true; break; }
                if (shared) break;
            }
            if (shared) continue;
            ChunkPos cp = new ChunkPos(c);
            j.level.getChunkSource().removeRegionTicket(TICKET, cp, 0, cp);
        }
        j.tickets = null;
    }

    /** For the abilities: set a block quietly (no neighbour updates, no drops); it goes to clients with its section. */
    public static void setQuiet(ServerLevel level, BlockPos p, BlockState st) { set(level, p, st); }

    /** Sets a block quietly and notes it, to be sent with its section. */
    private static void set(ServerLevel level, BlockPos p, BlockState st) {
        if (!level.setBlock(p, st, FLAGS)) return;
        var sections = DIRTY.computeIfAbsent(level, l -> new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>());
        long key = SectionPos.asLong(p);
        var rel = sections.get(key);
        if (rel == null) { rel = new it.unimi.dsi.fastutil.shorts.ShortOpenHashSet(); sections.put(key, rel); }
        rel.add(SectionPos.sectionRelativePos(p));
    }

    /**
     * Sends what changed since last time to the players watching it. Normally one block-change packet per section
     * (what an explosion sends; applying it never leaves a chunk half-rewritten for another thread to read) and the
     * light of the sections it touched and their neighbours. {@code craterSync = chunks} re-sends whole chunks.
     */
    private static void flushChunks() {
        if (DIRTY.isEmpty()) return;
        boolean whole = "chunks".equalsIgnoreCase(TOAServerConfig.CRATER_SYNC.get());
        for (Map.Entry<ServerLevel, it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<it.unimi.dsi.fastutil.shorts.ShortOpenHashSet>> e : DIRTY.entrySet()) {
            ServerLevel level = e.getKey();
            var cache = level.getChunkSource();
            var light = level.getLightEngine();
            // chunk -> the light sections to send
            it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<java.util.BitSet> lit = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
            for (var en : e.getValue().long2ObjectEntrySet()) {
                long key = en.getLongKey();
                int sx = SectionPos.x(key), sy = SectionPos.y(key), sz = SectionPos.z(key);
                long ck = ChunkPos.asLong(sx, sz);
                java.util.BitSet bits = lit.get(ck);
                if (bits == null) { bits = new java.util.BitSet(); lit.put(ck, bits); }
                int lo = sy - 1 - light.getMinLightSection(), n = light.getLightSectionCount();
                for (int i = lo; i <= lo + 2; i++) if (i >= 0 && i < n) bits.set(i);
                if (whole) continue;
                net.minecraft.world.level.chunk.LevelChunk ch = cache.getChunkNow(sx, sz);
                if (ch == null) continue;
                int idx = ch.getSectionIndexFromSectionY(sy);
                if (idx < 0 || idx >= ch.getSections().length) continue;
                List<net.minecraft.server.level.ServerPlayer> watching = cache.chunkMap.getPlayers(new ChunkPos(sx, sz), false);
                if (watching.isEmpty()) continue;
                var pkt = new net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket(
                        SectionPos.of(key), en.getValue(), ch.getSection(idx));
                for (net.minecraft.server.level.ServerPlayer sp : watching) sp.connection.send(pkt);
            }
            var relight = RELIGHT.computeIfAbsent(level, l -> new it.unimi.dsi.fastutil.longs.LongOpenHashSet());
            for (var en : lit.long2ObjectEntrySet()) {
                long ck = en.getLongKey();
                ChunkPos cp = new ChunkPos(ck);
                relight.add(ck);
                net.minecraft.world.level.chunk.LevelChunk ch = cache.getChunkNow(cp.x, cp.z);
                if (ch == null) continue;
                List<net.minecraft.server.level.ServerPlayer> watching = cache.chunkMap.getPlayers(cp, false);
                if (watching.isEmpty()) continue;
                Object pkt = whole
                        ? new net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket(ch, light, null, null)
                        : new net.minecraft.network.protocol.game.ClientboundLightUpdatePacket(cp, light, en.getValue(), en.getValue());
                for (net.minecraft.server.level.ServerPlayer sp : watching) sp.connection.send((net.minecraft.network.protocol.Packet<?>) pkt);
            }
        }
        DIRTY.clear();
        relightAge = 0;
    }

    /**
     * A second or two after the last change, sends the light of the touched chunks again: the lighting thread works
     * behind the world, so the first send may have gone before it finished.
     */
    private static void relightTail() {
        if (RELIGHT.isEmpty()) return;
        relightAge++;
        if (relightAge != 30 && relightAge != 90) return;
        boolean last = relightAge == 90;
        for (Map.Entry<ServerLevel, it.unimi.dsi.fastutil.longs.LongOpenHashSet> e : RELIGHT.entrySet()) {
            ServerLevel level = e.getKey();
            var cache = level.getChunkSource();
            it.unimi.dsi.fastutil.longs.LongIterator li = e.getValue().iterator();
            while (li.hasNext()) {
                ChunkPos cp = new ChunkPos(li.nextLong());
                if (cache.getChunkNow(cp.x, cp.z) == null) continue;
                List<net.minecraft.server.level.ServerPlayer> watching = cache.chunkMap.getPlayers(cp, false);
                if (watching.isEmpty()) continue;
                var pkt = new net.minecraft.network.protocol.game.ClientboundLightUpdatePacket(cp, level.getLightEngine(), null, null);
                for (net.minecraft.server.level.ServerPlayer sp : watching) sp.connection.send(pkt);
            }
        }
        if (last) RELIGHT.clear();
    }

    /** The small crater, centred on (x, z), its rim level with y (the top of the ground there). */
    public static void start(ServerLevel level, int x, int y, int z, long seed) { start(level, x, y, z, seed, RADIUS); }

    /** A crater of the given radius (up to {@link #BIG}). */
    public static void start(ServerLevel level, int x, int y, int z, long seed, int radius) {
        Job j = new Job(level, x, y, z, seed, Mth.clamp(radius, 3, BIG), false);
        ticket(j, chunksRound(x, z, Math.max(j.scorch, j.r + j.rim) + 1));
        JOBS.add(j);
    }

    /**
     * The rift torn across a strike at (x, y, z): along the line at right angles to the one from (fromX, fromZ),
     * {@code length} blocks long, up to fifteen wide and over forty deep in the middle (less on phones).
     */
    public static void rift(ServerLevel level, double fromX, double fromZ, int x, int y, int z, int length, long seed) {
        Job j = new Job(level, x, y, z, seed, 0, true);
        double fx = x + 0.5D - fromX, fz = z + 0.5D - fromZ, d = Math.hypot(fx, fz);
        if (d < 1.0E-6D) { fx = 0.0D; fz = 1.0D; d = 1.0D; }
        double ax = -fz / d, az = fx / d, px = -az, pz = ax;
        int half = length / 2;
        int wideHalf = Platform.ANDROID ? 9 : 15, narrowHalf = Platform.ANDROID ? 7 : 11;
        // the middle first, then out to both ends: it tears open from the strike
        LinkedHashMap<Long, int[]> cells = new LinkedHashMap<>();
        for (int i = 0; i <= 2 * half; i++) {
            int s = (i & 1) == 0 ? i / 2 : -(i + 1) / 2;
            double k = Math.abs(s) / (double) half;
            int width = Math.abs(s) < length / 8.0D ? wideHalf : narrowHalf;
            long h = (seed * 31L + s) * -7046029254386353131L;
            int jag = (int) ((h >>> 61) % 3L) - 1;
            int deep = Platform.ANDROID
                    ? Math.max(6, (int) Math.round(8.0D + 20.0D * (1.0D - k * k)) + jag)
                    : Math.max(8, (int) Math.round(12.0D + 34.0D * (1.0D - k * k)) + jag);
            for (int lat = -width; lat <= width; lat++) {
                double off = Math.abs(lat) / (width + 1.0D);
                int col = Math.max(1, (int) Math.round(deep * (1.0D - off)));
                int cx = (int) Math.floor(x + 0.5D + ax * s + px * lat), cz = (int) Math.floor(z + 0.5D + az * s + pz * lat);
                long key = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
                int[] c = cells.get(key);
                if (c == null) cells.put(key, new int[]{cx, cz, col, (int) (off * 100)});
                else if (col > c[2]) { c[2] = col; c[3] = Math.min(c[3], (int) (off * 100)); }
            }
        }
        int n = cells.size(), i = 0;
        j.rx = new int[n]; j.rz = new int[n]; j.rd = new int[n]; j.rl = new int[n];
        for (int[] c : cells.values()) { j.rx[i] = c[0]; j.rz[i] = c[1]; j.rd[i] = c[2]; j.rl[i] = c[3]; i++; }
        it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet rc = new it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet();
        for (int k = 0; k < n; k++) rc.add(ChunkPos.asLong(j.rx[k] >> 4, j.rz[k] >> 4));
        ticket(j, rc.toLongArray());
        JOBS.add(j);
    }

    public static void tick() {
        if (++resendClock % RESEND == 0 || JOBS.isEmpty()) flushChunks();
        if (JOBS.isEmpty()) { relightTail(); return; }
        long t0 = System.nanoTime();
        int budget = Load.budget(BUDGET);
        Iterator<Job> it = JOBS.iterator();
        while (it.hasNext()) {
            Job j = it.next();
            j.age++;
            if ((j.age % 40) == 0) com.trueoneabove.compat.DistantHorizonsCompat.busy(80);
            if (budget > 0 && System.nanoTime() - t0 < NANOS) budget = j.rift ? riftStep(j, budget, t0) : step(j, budget, t0);
            flushEject(j);
            if (j.stage >= 2 || j.age > MAX_AGE) {
                it.remove();
                release(j);
                if (j == smokeJob) checkSmoke(j);
                if (j == riftSmokeJob) checkRiftSmoke(j);
            }
        }
    }

    public static void reset() {
        JOBS.clear();
        DIRTY.clear();
        RELIGHT.clear();
        smokeJob = null;
        smokeState = 0;
        smokeReport = "";
        riftSmokeJob = null;
        riftSmokeState = 0;
        riftSmokeReport = "";
    }

    // ------------------------------------------------------------------ craters

    private static int step(Job j, int budget, long t0) {
        ServerLevel level = j.level;
        int n = j.cols.length / 2;
        while (j.stage == 0 && j.next < n && budget > 0) {
            if ((j.next & 7) == 0 && System.nanoTime() - t0 > NANOS) return budget;
            int dx = j.cols[j.next * 2], dz = j.cols[j.next * 2 + 1];
            int x = j.cx + dx, z = j.cz + dz;
            // the ticket is still loading this chunk: carry on next tick
            if (!level.hasChunk(x >> 4, z >> 4)) return budget;
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d <= j.r) budget -= bowl(j, x, z, d / j.r);
            else if (d <= j.r + j.rim) budget -= rim(j, x, z, (d - j.r) / j.rim);
            else if (d <= j.scorch) budget -= scorch(j, x, z, (d - j.r - j.rim) / Math.max(1.0D, j.scorch - j.r - j.rim)) + ((j.next & 3) == 0 ? 1 : 0);
            j.next++;
        }
        if (j.stage == 0 && j.next >= n) j.stage = 1;
        if (j.stage == 1 && budget > 0) {
            budget -= cracks(j);
            j.stage = 2;
        }
        return budget;
    }

    private static boolean breakable(ServerLevel level, BlockPos p, BlockState st) {
        return !st.hasBlockEntity() && st.getFluidState().isEmpty() && st.getDestroySpeed(level, p) >= 0.0F
                && !st.is(Blocks.DRAGON_EGG) && !Monolith.protects(level, p);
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
            set(level, p, Blocks.AIR.defaultBlockState());
            changed++;
            j.carved++;
            eject(j, p, st);
        }
        p.set(x, floor - 1, z);
        BlockState under = level.getBlockState(p);
        if (!under.isAir() && breakable(level, p, under)) {
            set(level, p, lining(j.rnd, rr));
            changed++;
            j.lined++;
        }
        if (rr < 0.32D) {
            // a second layer under the middle: it glows from below
            p.set(x, floor - 2, z);
            BlockState deeper = level.getBlockState(p);
            if (!deeper.isAir() && breakable(level, p, deeper)) {
                set(level, p, (j.rnd.nextFloat() < 0.7F ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState());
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
            set(level, p, Blocks.COARSE_DIRT.defaultBlockState());
            changed++;
        }
        double lip = 2.6D * Math.max(1.0D, j.r / (double) RADIUS);
        int h = (int) Math.round(lip * Math.pow(1.0D - t, 1.6D) + (j.rnd.nextFloat() - 0.5F) * 0.9F);
        for (int k = 0; k < h; k++) {
            p.set(x, sy + k, z);
            BlockState st = level.getBlockState(p);
            if (!st.isAir() && !(st.canBeReplaced() && st.getFluidState().isEmpty())) break;
            if (Monolith.protects(level, p)) break;
            float f = j.rnd.nextFloat();
            Block b = f < 0.4F ? Blocks.COARSE_DIRT : f < 0.65F ? Blocks.COBBLED_DEEPSLATE : f < 0.85F ? Blocks.TUFF : Blocks.BLACKSTONE;
            set(level, p, b.defaultBlockState());
            changed++;
        }
        return Math.max(1, changed);
    }

    /** Natural ground only (never anyone's floor or wall): earth, sand, gravel, stone, snow, terracotta. */
    private static boolean natural(BlockState st) {
        return st.is(BlockTags.DIRT) || st.is(BlockTags.SAND) || st.is(BlockTags.BASE_STONE_OVERWORLD)
                || st.is(BlockTags.TERRACOTTA) || st.is(Blocks.GRAVEL) || st.is(Blocks.SNOW_BLOCK)
                || st.is(Blocks.CLAY) || st.is(Blocks.DIRT_PATH) || st.is(Blocks.FARMLAND);
    }

    /** The scorched ground past the rim: patchy, thinning out with distance (t = 0 at the rim, 1 at the edge). */
    private static int scorch(Job j, int x, int z, double t) {
        if (j.rnd.nextDouble() > 0.9D * Math.pow(1.0D - t, 0.6D)) return 0;
        ServerLevel level = j.level;
        int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, sy, z);
        int changed = 0;
        // grass and flowers burn away
        BlockState plant = level.getBlockState(p);
        if (!plant.isAir() && plant.canBeReplaced() && plant.getFluidState().isEmpty() && breakable(level, p, plant)) {
            set(level, p, Blocks.AIR.defaultBlockState());
            changed++;
        }
        p.set(x, sy - 1, z);
        BlockState st = level.getBlockState(p);
        if (st.isAir() || !natural(st) || !breakable(level, p, st)) return changed;
        double r = j.rnd.nextDouble();
        Block to = t < 0.3D && r < 0.14D ? Blocks.MAGMA_BLOCK
                : t < 0.6D ? (r < 0.55D ? Blocks.COBBLED_DEEPSLATE : Blocks.BASALT)
                : (r < 0.75D ? Blocks.COARSE_DIRT : Blocks.COBBLED_DEEPSLATE);
        set(level, p, to.defaultBlockState());
        changed++;
        j.scorched++;
        if (t < 0.5D && j.rnd.nextBoolean()) {
            p.set(x, sy - 2, z);
            BlockState below = level.getBlockState(p);
            if (!below.isAir() && natural(below) && breakable(level, p, below)) {
                set(level, p, (j.rnd.nextBoolean() ? Blocks.COBBLED_DEEPSLATE : Blocks.BASALT).defaultBlockState());
                changed++;
            }
        }
        return changed;
    }

    /** Cracks running out from the rim, glowing at the bottom here and there. */
    private static int cracks(Job j) {
        int n = Platform.ANDROID ? 5 : 7, changed = 0;
        if (j.r > RADIUS) n += Platform.ANDROID ? 2 : 4;
        for (int i = 0; i < n; i++) {
            double a = (i + j.rnd.nextDouble() * 0.6D) * Math.PI * 2.0D / n;
            double ca = Math.cos(a), sa = Math.sin(a), wob = j.rnd.nextDouble() * 10.0D;
            int len = 7 + j.r / 3 + j.rnd.nextInt(7);
            for (int s = 0; s <= len; s++) {
                double d = j.r - 1 + s, off = Math.sin(s * 0.7D + wob) * 0.9D;
                int x = j.cx + (int) Math.round(ca * d - sa * off), z = j.cz + (int) Math.round(sa * d + ca * off);
                int deep = Math.max(1, (int) Math.round((3.5D + j.r / 12.0D) * (1.0D - s / (double) (len + 1))));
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
            set(level, p, Blocks.AIR.defaultBlockState());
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
            set(level, p, Blocks.AIR.defaultBlockState());
            changed++;
        }
        p.set(x, sy - deep - 1, z);
        BlockState bottom = level.getBlockState(p);
        if (!bottom.isAir() && breakable(level, p, bottom)) {
            set(level, p, (j.rnd.nextFloat() < 0.35F ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState());
            changed++;
        }
        return changed;
    }

    // ------------------------------------------------------------------ the rift

    private static int riftStep(Job j, int budget, long t0) {
        ServerLevel level = j.level;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int n = j.rx.length;
        while (j.next < n && budget > 0) {
            if ((j.next & 7) == 0 && System.nanoTime() - t0 > NANOS) return budget;
            int x = j.rx[j.next], z = j.rz[j.next];
            if (!level.hasChunk(x >> 4, z >> 4)) return budget;
            int floor = j.cy - j.rd[j.next];
            double off = j.rl[j.next] / 100.0D;
            j.next++;
            int top = Math.min(j.cy + ABOVE, Math.max(j.cy, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z)));
            // it goes deep: through caves, aquifers and lava lakes. Columns with any fluid in them stay as they are
            boolean wet = false;
            for (int y = top; y >= floor - 2 && !wet; y--) wet = !level.getFluidState(p.set(x, y, z)).isEmpty();
            if (wet || floor <= level.getMinBuildHeight() + 2) { budget--; continue; }
            int changed = 0;
            for (int y = top; y >= floor; y--) {
                p.set(x, y, z);
                BlockState st = level.getBlockState(p);
                if (st.isAir() || !breakable(level, p, st)) continue;
                set(level, p, Blocks.AIR.defaultBlockState());
                changed++;
                j.carved++;
                eject(j, p, st);
            }
            p.set(x, floor - 1, z);
            BlockState under = level.getBlockState(p);
            if (!under.isAir() && breakable(level, p, under)) {
                float f = j.rnd.nextFloat();
                Block b = off < 0.35D ? (f < 0.5F ? Blocks.MAGMA_BLOCK : f < 0.8F ? Blocks.BLACKSTONE : Blocks.GILDED_BLACKSTONE)
                        : (f < 0.4F ? Blocks.BLACKSTONE : f < 0.7F ? Blocks.BASALT : f < 0.9F ? Blocks.COBBLED_DEEPSLATE : Blocks.MAGMA_BLOCK);
                set(level, p, b.defaultBlockState());
                changed++;
                j.lined++;
            }
            budget -= Math.max(1, changed);
        }
        if (j.next >= n) j.stage = 2;
        return budget;
    }

    // ------------------------------------------------------------------ thrown blocks, rain pits

    /**
     * Blocks torn out of the ground around (x, z) and flung outwards as real falling blocks (they land where they
     * land and drop nothing if they can't). Only natural ground, never anything protected.
     */
    public static void fling(ServerLevel level, double x, double z, double rMin, double rMax, int count, long seed) {
        RandomSource rnd = RandomSource.create(seed * 131L + 17L);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < count; i++) {
            double th = rnd.nextDouble() * Math.PI * 2.0D, r = rMin + (rMax - rMin) * Math.sqrt(rnd.nextDouble());
            int bx = (int) Math.floor(x + Math.cos(th) * r), bz = (int) Math.floor(z + Math.sin(th) * r);
            if (!level.hasChunk(bx >> 4, bz >> 4)) continue;
            int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
            p.set(bx, sy, bz);
            BlockState st = level.getBlockState(p);
            if (st.isAir() || !natural(st) || !breakable(level, p, st)) continue;
            if (!level.getFluidState(p.above()).isEmpty()) continue;
            FallingBlockEntity fb = FallingBlockEntity.fall(level, p.immutable(), st);
            fb.dropItem = false;
            double out = 0.35D + 0.9D * rnd.nextDouble() * (1.0D - r / (rMax + 1.0D) * 0.5D), up = 0.7D + 1.1D * rnd.nextDouble();
            fb.setDeltaMovement(Math.cos(th) * out, up, Math.sin(th) * out);
        }
    }

    /** A small pit where a sword of the rain lands: a little bowl of radius r at the top of the ground at (x, z). */
    public static void pit(ServerLevel level, int x, int z, int r, RandomSource rnd) {
        if (!level.hasChunk(x >> 4, z >> 4)) return;
        int cy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, cy, z);
        BlockState centre = level.getBlockState(p);
        if (centre.isAir() || !natural(centre)) return;
        double depth = r * 0.6D;
        int lower = (int) Math.ceil(depth);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -lower - 1; dy <= r; dy++) {
                    if (!level.getFluidState(p.set(x + dx, cy + dy, z + dz)).isEmpty()) return;
                }
            }
        }
        level.levelEvent(2001, new BlockPos(x, cy, z), Block.getId(centre));
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int bottom = Integer.MAX_VALUE;
                for (int dy = r; dy >= -lower; dy--) {
                    double v = dy < 0 ? dy / depth : dy / (double) r;
                    if ((dx * dx + dz * dz) / (double) (r * r) + v * v > 1.0D) continue;
                    p.set(x + dx, cy + dy, z + dz);
                    BlockState st = level.getBlockState(p);
                    bottom = cy + dy;
                    if (st.isAir() || !breakable(level, p, st)) continue;
                    if (!natural(st) && !st.canBeReplaced()) continue;
                    set(level, p, Blocks.AIR.defaultBlockState());
                }
                if (bottom == Integer.MAX_VALUE || rnd.nextFloat() > 0.45F) continue;
                p.set(x + dx, bottom - 1, z + dz);
                BlockState st = level.getBlockState(p);
                if (!st.isAir() && natural(st) && breakable(level, p, st)) {
                    set(level, p, (rnd.nextFloat() < 0.6F ? Blocks.COARSE_DIRT : Blocks.BLACKSTONE).defaultBlockState());
                }
            }
        }
    }

    // ------------------------------------------------------------------ debris for the clients

    private static void eject(Job j, BlockPos p, BlockState st) {
        if (j.ejectN >= j.ejectPos.length || j.rnd.nextInt(5) != 0) return;
        // (where entities don't tick, a thrown block would hang in the air)
        if (!j.level.isPositionEntityTicking(p)) return;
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

    public static int smokeState, riftSmokeState;
    public static String smokeReport = "", riftSmokeReport = "";
    private static Job smokeJob, riftSmokeJob;

    /** Dry ground for the smoke test: searched outward from (ox, oz) in rings, any direction (worlds differ every run). */
    private static BlockPos dryGround(ServerLevel level, int ox, int oz) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int ring = 0; ring < 6; ring++) {
            int n = Math.max(1, ring * 8), d = ring * 64;
            for (int k = 0; k < n; k++) {
                double a = k * Math.PI * 2.0D / n;
                int x = ox + (int) Math.round(Math.cos(a) * d), z = oz + (int) Math.round(Math.sin(a) * d);
                level.getChunk(x >> 4, z >> 4);
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (!level.getFluidState(p.set(x, y, z)).isEmpty() || !level.getFluidState(p.set(x, y - 1, z)).isEmpty()) continue;
                BlockState below = level.getBlockState(p.set(x, y - 1, z));
                if (!below.blocksMotion() || below.is(BlockTags.LOGS)) continue;
                return new BlockPos(x, y, z);
            }
        }
        return null;
    }

    /** Dry ground: tries the first spot, then the same search out in the other three directions from spawn. */
    private static BlockPos dryGround(ServerLevel level, BlockPos spawn, int dx, int dz) {
        int[][] dirs = {{dx, dz}, {-dz, dx}, {-dx, -dz}, {dz, -dx}};
        for (int[] d : dirs) {
            BlockPos at = dryGround(level, spawn.getX() + d[0], spawn.getZ() + d[1]);
            if (at != null) return at;
        }
        return null;
    }

    /** Smoke test only: generates the chunks round a spot now, so a slow runner can't leave the carve with nothing loaded. */
    private static void preload(ServerLevel level, int x, int z, int chunks) {
        for (int cx = (x >> 4) - chunks; cx <= (x >> 4) + chunks; cx++) {
            for (int cz = (z >> 4) - chunks; cz <= (z >> 4) + chunks; cz++) level.getChunk(cx, cz);
        }
    }

    /** TOA_SMOKE: blast a crater and tear a short rift into dry ground away from spawn, and check them afterwards. */
    public static void startSmoke(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos spawn = level.getSharedSpawnPos();
        BlockPos at = dryGround(level, spawn, 240, 240);
        if (at != null) {
            preload(level, at.getX(), at.getZ(), 7);
            start(level, at.getX(), at.getY(), at.getZ(), 1234L);
            smokeJob = JOBS.get(JOBS.size() - 1);
            smokeState = 1;
        } else {
            smokeState = 3;
            smokeReport = "no dry ground found";
        }
        BlockPos rat = dryGround(level, spawn, -440, 240);
        // not inside the crater's own blast
        if (rat != null && at != null && rat.distSqr(at) < 120 * 120) rat = dryGround(level, rat.getX() + 200, rat.getZ() + 200);
        if (rat != null) {
            preload(level, rat.getX() - 15, rat.getZ(), 6);
            rift(level, rat.getX() - 30.0D, rat.getZ(), rat.getX(), rat.getY(), rat.getZ(), 40, 4321L);
            riftSmokeJob = JOBS.get(JOBS.size() - 1);
            riftSmokeState = 1;
        } else {
            riftSmokeState = 3;
            riftSmokeReport = "no dry ground found";
        }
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

    private static void checkRiftSmoke(Job j) {
        riftSmokeJob = null;
        // the middle column is carved at least a few blocks down (unless it hit water, then others carry it)
        boolean ok = j.stage >= 2 && j.carved > 400 && j.lined > 40;
        riftSmokeState = ok ? 2 : 3;
        riftSmokeReport = "carved=" + j.carved + " lined=" + j.lined + " columns=" + j.rx.length + " at " + j.cx + "," + j.cy + "," + j.cz
                + " ticks=" + j.age;
    }
}
