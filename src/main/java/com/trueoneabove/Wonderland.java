package com.trueoneabove;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.ITeleporter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Random;
import java.util.function.Function;

/** Sends entities to a dimension from the wonderland.jar mod (mod id "the_wonderland"), if it is installed. */
public final class Wonderland {
    public static final String NAMESPACE = "the_wonderland";
    private static final Random RNG = new Random();

    private Wonderland() {}

    /** Every loaded dimension that belongs to wonderland.jar. */
    public static List<ServerLevel> candidates(MinecraftServer server) {
        List<ServerLevel> byNamespace = new ArrayList<>();
        List<ServerLevel> byName = new ArrayList<>();
        for (ResourceKey<Level> key : server.levelKeys()) {
            ServerLevel level = server.getLevel(key);
            if (level == null) continue;
            ResourceLocation id = key.location();
            if (id.getNamespace().equals(NAMESPACE)) byNamespace.add(level);
            else if (!id.getNamespace().equals("minecraft") && id.getPath().contains("wonderland")) byName.add(level);
        }
        if (!byNamespace.isEmpty()) {
            for (ServerLevel l : byNamespace) {
                if (l.dimension().location().getPath().equals("wonderland")) return List.of(l);
            }
            List<ServerLevel> named = new ArrayList<>();
            for (ServerLevel l : byNamespace) if (l.dimension().location().getPath().contains("wonderland")) named.add(l);
            return named.isEmpty() ? byNamespace : named;
        }
        return byName;
    }

    private static final Map<UUID, String> CHOICE = new HashMap<>();

    /** Remembers which dimension this player picked in the menu ("" clears it). */
    public static void choose(UUID id, String dim) {
        if (dim == null || dim.isBlank()) CHOICE.remove(id); else CHOICE.put(id, dim.trim());
    }

    public static void forget(UUID id) { CHOICE.remove(id); }

    public static void reset() { CHOICE.clear(); }

    /** The player's menu choice, else the configured dimension, else a random wonderland.jar one, else null. */
    public static ServerLevel pick(MinecraftServer server, UUID who) {
        String cfg = who == null ? null : CHOICE.get(who);
        if (cfg != null && ResourceLocation.tryParse(cfg) != null
                && server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.tryParse(cfg))) == null) {
            cfg = null;
        }
        if (cfg == null || cfg.isEmpty()) {
            try {
                cfg = TOAServerConfig.WONDERLAND_DIM.get().trim();
            } catch (RuntimeException e) {
                cfg = "";
            }
        }
        if (!cfg.isEmpty()) {
            ResourceLocation id = ResourceLocation.tryParse(cfg);
            if (id != null) {
                ServerLevel l = server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
                if (l != null) return l;
            }
        }
        List<ServerLevel> c = candidates(server);
        // Without wonderland.jar, rifts lead to JayRSky instead.
        return c.isEmpty() ? server.getLevel(ModContent.JAYRSKY) : c.get(RNG.nextInt(c.size()));
    }

    public static boolean isWonderland(Level level) {
        return level.dimension().location().getNamespace().equals(NAMESPACE);
    }

    /** Where a hole opened in {@code level} leads: out of wonderland back to the overworld, otherwise into it. */
    /** Lesser rifts (Power of JayRSky) always lead to JayRSky, or home when opened inside it. */
    public static ServerLevel jayrskyFor(ServerLevel level) {
        if (ModContent.isJayRSky(level)) return level.getServer().overworld();
        return level.getServer().getLevel(ModContent.JAYRSKY);
    }

    /** Wonderland dimensions and JayRSky: rifts opened inside them can lead home. */
    public static boolean isOtherworld(Level level) {
        return isWonderland(level) || ModContent.isJayRSky(level) || ModContent.isYuyoUru(level);
    }

    public static ServerLevel destinationFor(ServerLevel level, UUID who) {
        ServerLevel p = pick(level.getServer(), who);
        boolean same = p != null && (p == level || (isWonderland(level) && isWonderland(p)));
        // Already where the rift would lead: it leads home instead.
        if (isOtherworld(level) && (p == null || same)) return level.getServer().overworld();
        return same ? null : p;
    }

    /** Moves the entity to {@code dest}. Returns true if it actually went. */
    public static boolean send(Entity e, ServerLevel dest) { return send(e, dest, null); }

    /**
     * As {@link #send(Entity, ServerLevel)}; a non-player given {@code at} goes there (a rift sends a crowd to one
     * place found once, instead of searching, and maybe generating, the ground for each of them).
     */
    public static boolean send(Entity e, ServerLevel dest, Vec3 at) {
        if (dest == null || !e.isAlive() || e.level() == dest) return false;
        if (at != null && !(e instanceof ServerPlayer)) {
            if (!e.canChangeDimensions()) return false;
            e.stopRiding();
            return e.changeDimension(dest, new Spot(at)) != null;
        }
        double[] xz = arrivalXZ(e, dest);
        Vec3 spot = findSpot(dest, xz[0], xz[1]);
        if (e instanceof ServerPlayer sp) {
            sp.stopRiding();
            sp.teleportTo(dest, spot.x, spot.y, spot.z, sp.getYRot(), sp.getXRot());
            sp.sendSystemMessage(Component.literal(ModContent.isJayRSky(dest)
                    ? "§b§oThe horizon of JayRSky opens beneath you..."
                    : ModContent.isYuyoUru(dest) ? "§d§oYou drill through into YuyoUru. Teto's world."
                    : isWonderland(dest) ? "§8§oReality gave way beneath you..." : "§7§oThe rift carried you home."));
            return true;
        }
        if (!e.canChangeDimensions()) return false;
        e.stopRiding();
        return e.changeDimension(dest, new Spot(spot)) != null;
    }

    /** Where in {@code dest}'s x/z an entity that is sent there now would arrive. */
    private static double[] arrivalXZ(Entity e, ServerLevel dest) {
        double x = e.getX(), z = e.getZ();
        if (e instanceof ServerPlayer p && isOtherworld(p.level()) && !isOtherworld(dest)) {
            // Leaving wonderland: go back to the player's bed/spawn, not the same coordinates.
            BlockPos home = p.getRespawnPosition();
            if (home == null) home = dest.getSharedSpawnPos();
            x = home.getX() + 0.5D;
            z = home.getZ() + 0.5D;
        }
        return new double[]{x, z};
    }

    private static final TicketType<ChunkPos> ARRIVAL = TicketType.create("trueoneabove_arrival",
            Comparator.comparingLong(ChunkPos::toLong), 400);

    /**
     * Asks the server to load (and, if need be, generate) the ground an arrival will use, off the main thread, so that
     * when the rift opens its victims land in a chunk that is already there instead of the tick stalling to make it.
     */
    public static void preload(ServerLevel dest, double x, double z) {
        if (dest == null) return;
        dest.getChunkSource().addRegionTicket(ARRIVAL, new ChunkPos(BlockPos.containing(x, 0, z)), 1, new ChunkPos(BlockPos.containing(x, 0, z)));
    }

    /** As {@link #preload(ServerLevel, double, double)}, for where {@code e} would arrive. */
    public static void preload(ServerLevel dest, Entity e) {
        if (dest == null) return;
        double[] xz = arrivalXZ(e, dest);
        preload(dest, xz[0], xz[1]);
    }

    /** Finds floor with two free blocks above it near x/z; falls back to the world spawn. */
    private static Vec3 findSpot(ServerLevel dest, double x, double z) {
        if (ModContent.isJayRSky(dest)) return findSkySpot(dest, x, z);
        // Offsets stay within the arrival chunk and its direct neighbours: every extra chunk generated here
        // blocks the server thread (this is what caused the "Can't keep up" stall).
        int[][] offsets = {{0, 0}, {6, 0}, {-6, 0}, {0, 6}, {0, -6}};
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int min = dest.getMinBuildHeight() + 1, max = dest.getMaxBuildHeight() - 3;
        for (int[] o : offsets) {
            int bx = (int) Math.floor(x) + o[0], bz = (int) Math.floor(z) + o[1];
            dest.getChunk(bx >> 4, bz >> 4);
            for (int y = min; y < max; y++) {
                p.set(bx, y, bz);
                if (!free(dest, p)) continue;
                p.set(bx, y + 1, bz);
                if (!free(dest, p)) continue;
                p.set(bx, y - 1, bz);
                if (dest.getBlockState(p).getCollisionShape(dest, p).isEmpty()) continue;
                if (!dest.getBlockState(p).getFluidState().isEmpty()) continue;
                return new Vec3(bx + 0.5D, y, bz + 0.5D);
            }
        }
        if (ModContent.isJayRSky(dest)) return platform(dest, (int) Math.floor(x), (int) Math.floor(z));
        BlockPos s = dest.getSharedSpawnPos();
        return new Vec3(s.getX() + 0.5D, Math.max(s.getY(), dest.getMinBuildHeight() + 2), s.getZ() + 0.5D);
    }

    /** JayRSky: one chunk, read from its heightmap, nearest island top to the arrival point; else a glass pad. */
    private static Vec3 findSkySpot(ServerLevel dest, double x, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        ChunkAccess c = dest.getChunk(bx >> 4, bz >> 4);
        int ox = bx & ~15, oz = bz & ~15;
        int best = Integer.MAX_VALUE, bestX = 0, bestY = 0, bestZ = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int lx = 1; lx < 16; lx += 2) {
            for (int lz = 1; lz < 16; lz += 2) {
                int top = c.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, lx, lz);
                if (top < dest.getMinBuildHeight() + 2 || top > dest.getMaxBuildHeight() - 4) continue;
                if (!c.getBlockState(p.set(ox + lx, top, oz + lz)).getFluidState().isEmpty()) continue;
                int dx = ox + lx - bx, dz = oz + lz - bz, d = dx * dx + dz * dz;
                if (d < best) { best = d; bestX = ox + lx; bestY = top + 1; bestZ = oz + lz; }
            }
        }
        if (best != Integer.MAX_VALUE) return new Vec3(bestX + 0.5D, bestY, bestZ + 0.5D);
        return platform(dest, bx, bz);
    }

    /** JayRSky is mostly open sky: if no island is under the arrival point, build a small glass landing pad. */
    private static Vec3 platform(ServerLevel dest, int bx, int bz) {
        int y = 110;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (Math.abs(dx) == 3 && Math.abs(dz) == 3) continue;
                p.set(bx + dx, y, bz + dz);
                if (!dest.getBlockState(p).isAir()) continue;
                boolean center = dx == 0 && dz == 0;
                boolean rim = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                dest.setBlockAndUpdate(p, (center ? Blocks.SEA_LANTERN
                        : rim ? Blocks.CYAN_STAINED_GLASS : Blocks.LIGHT_BLUE_STAINED_GLASS).defaultBlockState());
            }
        }
        return new Vec3(bx + 0.5D, y + 1, bz + 0.5D);
    }

    /** Used by the CI smoke test. */
    public static Vec3 probe(ServerLevel level) { return findSpot(level, 0.5D, 0.5D); }

    /** Where something at (x, z) arrives in {@code dest} (may generate a chunk or two: call it once, not per victim). */
    public static Vec3 arrival(ServerLevel dest, double x, double z) { return findSpot(dest, x, z); }

    private static boolean free(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos).getFluidState().isEmpty();
    }

    private record Spot(Vec3 pos) implements ITeleporter {
        @Override
        public PortalInfo getPortalInfo(Entity entity, ServerLevel dest, Function<ServerLevel, PortalInfo> defaultPortalInfo) {
            return new PortalInfo(pos, Vec3.ZERO, entity.getYRot(), entity.getXRot());
        }
    }
}
