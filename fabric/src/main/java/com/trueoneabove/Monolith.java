package com.trueoneabove;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Comparator;

/**
 * The JayRSky monolith: a striped obelisk on a floating platform at the centre of every JayRSky dimension,
 * coloured like the JayRSky emblem (deep obsidian body, teal-to-blue diagonal stripes, glowing edges).
 * Built once per world, in the background, with chunks loaded through a temporary ticket.
 */
public final class Monolith {
    private Monolith() {}

    public static final int CX = 0, CZ = 0, BASE_Y = 96, HEIGHT = 88, PLATFORM_R = 18;
    public static final int TOP = BASE_Y + HEIGHT + 4;
    private static final int MIN_Y = BASE_Y - 1, SPAN = PLATFORM_R * 2 + 1;
    private static final long VOLUME = (long) SPAN * SPAN * (TOP - MIN_Y + 1);
    private static final TicketType TICKET = Compat.ticket("monolith", 400);

    public static final class Data extends SavedData {
        boolean built;

        static Data load(CompoundTag tag) { Data d = new Data(); d.built = tag.getBooleanOr("built", false); return d; }

        public CompoundTag save(CompoundTag tag) { tag.putBoolean("built", built); return tag; }
    }

    /** 0 = not checked yet, 1 = building, 2 = done. */
    private static int state;
    private static long cursor;
    private static int placed;

    public static boolean done() { return state == 2; }

    public static int placed() { return placed; }

    public static void reset() { state = 0; cursor = 0; placed = 0; }

    /** The monolith can't be carved by the universe cut. */
    public static boolean protects(Level level, BlockPos p) {
        if (!ModContent.isJayRSky(level)) return false;
        int dx = p.getX() - CX, dz = p.getZ() - CZ;
        return dx * dx + dz * dz <= (PLATFORM_R + 2) * (PLATFORM_R + 2) && p.getY() >= MIN_Y - 2 && p.getY() <= TOP + 2;
    }

    private static final net.minecraft.world.level.saveddata.SavedDataType<Data> TYPE =
            Compat.savedData("monolith", Data::new, Data::load, Data::save);

    private static Data data(ServerLevel sky) {
        return sky.getDataStorage().computeIfAbsent(TYPE);
    }

    public static void tick(MinecraftServer server) {
        if (state == 2) return;
        ServerLevel sky = server.getLevel(ModContent.JAYRSKY);
        if (sky == null) { state = 2; return; }
        if (state == 0) {
            if (data(sky).built) { state = 2; return; }
            state = 1;
        }
        int c0 = (CX - PLATFORM_R) >> 4, c1 = (CX + PLATFORM_R) >> 4, d0 = (CZ - PLATFORM_R) >> 4, d1 = (CZ + PLATFORM_R) >> 4;
        boolean ready = true;
        for (int cx = c0; cx <= c1; cx++) {
            for (int cz = d0; cz <= d1; cz++) {
                ChunkPos cp = new ChunkPos(cx, cz);
                sky.getChunkSource().addTicketWithRadius(TICKET, cp, 0);
                if (sky.getChunkSource().getChunkNow(cx, cz) == null) ready = false;
            }
        }
        if (!ready) return;

        long deadline = System.nanoTime() + 4_000_000L;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        while (cursor < VOLUME) {
            long i = cursor++;
            int x = (int) (i % SPAN) - PLATFORM_R, z = (int) ((i / SPAN) % SPAN) - PLATFORM_R;
            int y = MIN_Y + (int) (i / ((long) SPAN * SPAN));
            BlockState st = blockAt(x, y, z);
            if (st != null) {
                p.set(CX + x, y, CZ + z);
                if (sky.getBlockState(p) != st) { sky.setBlock(p, st, 2 | 16 | 32); placed++; }
            }
            if ((i & 127) == 127 && System.nanoTime() > deadline) return;
        }
        for (int cx = c0; cx <= c1; cx++) {
            for (int cz = d0; cz <= d1; cz++) {
                ChunkPos cp = new ChunkPos(cx, cz);
                sky.getChunkSource().removeTicketWithRadius(TICKET, cp, 0);
            }
        }
        Data d = data(sky);
        d.built = true;
        d.setDirty();
        state = 2;
        LogUtils.getLogger().info("TheTrueOneAbove: raised the JayRSky monolith ({} blocks)", placed);
    }

    /** The shape. Null = leave whatever is there. */
    private static BlockState blockAt(int x, int y, int z) {
        int r2 = x * x + z * z, R = PLATFORM_R;
        if (y == MIN_Y) return r2 <= R * R ? Blocks.OBSIDIAN.defaultBlockState() : null;
        if (y == BASE_Y) {
            if (r2 > R * R) return null;
            double r = Math.sqrt(r2);
            if (r > R - 1.1D) return Blocks.SEA_LANTERN.defaultBlockState();
            if (Math.abs(r - 12.0D) < 0.55D) return Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.CYAN).defaultBlockState();
            if (Math.abs(x) == Math.abs(z) && r > 8.5D) return Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.LIGHT_BLUE).defaultBlockState();
            return Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.BLACK).defaultBlockState();
        }
        int h = y - BASE_Y;
        int ax = Math.abs(x), az = Math.abs(z);
        if (h <= HEIGHT) {
            double t = (h - 1) / (double) (HEIGHT - 1);
            int s = (int) Math.round(6.0D - 3.0D * t);
            if (ax > s || az > s) return null;
            if (h == HEIGHT) return Blocks.OBSIDIAN.defaultBlockState();
            if (ax < s && az < s) return null;
            if (ax == s && az == s) return Blocks.SEA_LANTERN.defaultBlockState();
            int u = ax == s ? (x > 0 ? z : -z) : (z > 0 ? -x : x);
            if (Math.floorMod(h + u, 10) < 4) {
                return (t < 0.34D ? Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.CYAN) : t < 0.67D ? Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.LIGHT_BLUE) : Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.BLUE)).defaultBlockState();
            }
            return Blocks.OBSIDIAN.defaultBlockState();
        }
        int s = 3 - (h - HEIGHT - 1);
        if (s < 0 || ax > s || az > s) return null;
        return Blocks.SEA_LANTERN.defaultBlockState();
    }
}
