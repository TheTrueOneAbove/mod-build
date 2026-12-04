package com.trueoneabove;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.trueoneabove.net.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Will of JayRSky (Jump + Right Shift): opens a white hole and a menu; the chosen dimension's land is copied
 * into the chunks around the caster. Works with every loaded dimension, wonderland.jar's included.
 * Source chunks load through a temporary ticket (worldgen stays off the main thread) and blocks are copied under a
 * per-tick time budget, so even a phone-hosted world never stalls.
 */
public final class Will {
    private Will() {}

    private static final TicketType TICKET = Compat.ticket("will", 400);
    /** Send to clients, keep exact shapes (no neighbour reshaping), no item drops. */
    private static final int FLAGS = 2 | 16 | 32;
    private static final long BUDGET_NANOS = 5_000_000L;
    private static final int SESSION_TICKS = 1200;

    private static final class Session {
        final ServerLevel level;
        final Vec3 pos;
        final boolean lesser;
        int age;
        boolean busy;

        Session(ServerLevel level, Vec3 pos, boolean lesser) { this.level = level; this.pos = pos; this.lesser = lesser; }
    }

    private static final class Job {
        final UUID owner;
        final ServerLevel src, dst;
        final String srcName;
        /** {srcX, srcZ, dstX, dstZ} per chunk, centre first. */
        final List<int[]> pairs;
        final int minY, maxY;
        int idx, sy = Integer.MIN_VALUE, cursor, changed;

        Job(UUID owner, ServerLevel src, ServerLevel dst, String srcName, List<int[]> pairs, int minY, int maxY) {
            this.owner = owner; this.src = src; this.dst = dst; this.srcName = srcName;
            this.pairs = pairs; this.minY = minY; this.maxY = maxY;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final List<Job> JOBS = new ArrayList<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    private static void sound(Level level, Vec3 p, SoundEvent e, float vol, float pitch) {
        level.playSound(null, p.x, p.y, p.z, e, SoundSource.PLAYERS, vol, pitch);
    }

    private static void hole(ServerLevel level, UUID owner, Vec3 pos, boolean lesser, boolean active) {
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        pos.x, pos.y, pos.z, 192.0D, level.dimension())),
                new Packets.WhiteHole(owner, pos.x, pos.y, pos.z, lesser, active));
    }

    /** Every loaded dimension except the caster's own: vanilla first, then JayRSky, wonderland.jar, the rest. */
    private static List<String> dimensions(MinecraftServer server, ServerLevel here) {
        List<String> out = new ArrayList<>();
        for (ResourceKey<Level> k : server.levelKeys()) {
            if (k.equals(here.dimension())) continue;
            out.add(k.identifier().toString());
        }
        out.sort(Comparator.comparingInt((String s) -> s.startsWith("minecraft:") ? 0
                : s.startsWith(TrueOneAboveMod.MODID + ":") ? 1
                : s.startsWith(Wonderland.NAMESPACE + ":") ? 2 : 3).thenComparing(s -> s));
        return out;
    }

    public static void cast(ServerPlayer p) {
        boolean full = TrueOneAboveMod.isTheOne(p);
        if (!full && !Powers.hasAuthority(p) && !Armor.wears(p, net.minecraft.world.entity.EquipmentSlot.HEAD)) return;
        UUID id = p.getUUID();
        for (Job j : JOBS) {
            if (j.owner.equals(id)) {
                p.sendSystemMessage(Component.literal("§7The Will is still reshaping the world..."), true);
                return;
            }
        }
        Session open = SESSIONS.get(id);
        if (open == null) {
            long now = p.level().getServer().getTickCount();
            Long last = COOLDOWN.get(id);
            if (last != null && now >= last && now - last < (full ? 40 : 100)) return;
            Vec3 pos = p.getEyePosition().add(p.getLookAngle().scale(4.5D)).add(0.0D, 0.8D, 0.0D);
            open = new Session(p.level(), pos, !full);
            SESSIONS.put(id, open);
            hole(p.level(), id, pos, !full, true);
            sound(p.level(), pos, SoundEvents.BEACON_ACTIVATE, 2.5F, 1.6F);
            sound(p.level(), pos, SoundEvents.END_PORTAL_SPAWN, 1.5F, 2.0F);
            sound(p.level(), pos, SoundEvents.AMETHYST_BLOCK_CHIME, 2.0F, 0.5F);
        }
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> p),
                new Packets.WillMenu(full, dimensions(p.level().getServer(), p.level())));
    }

    public static void close(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null || s.busy) return;
        SESSIONS.remove(p.getUUID());
        hole(s.level, p.getUUID(), s.pos, s.lesser, false);
        sound(s.level, s.pos, SoundEvents.BEACON_DEACTIVATE, 1.5F, 1.6F);
    }

    public static void bring(ServerPlayer p, String dim, int radius, boolean fromSpawn) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null || s.busy) return;
        boolean full = TrueOneAboveMod.isTheOne(p);
        if (!full && !Powers.hasAuthority(p) && !Armor.wears(p, net.minecraft.world.entity.EquipmentSlot.HEAD)) return;
        Identifier rl = Identifier.tryParse(dim);
        if (rl == null) return;
        ServerLevel src = p.level().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, rl));
        ServerLevel dst = p.level();
        if (src == null || src == dst || dst != s.level) return;

        int r = full ? Mth.clamp(radius, 0, 1) : 0;
        ChunkPos tc = p.chunkPosition();
        ChunkPos sc = fromSpawn ? ChunkPos.containing(Compat.sharedSpawn(src)) : tc;
        List<int[]> pairs = new ArrayList<>();
        for (int d = 0; d <= r; d++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != d) continue;
                    pairs.add(new int[]{sc.x() + dx, sc.z() + dz, tc.x() + dx, tc.z() + dz});
                }
            }
        }
        int minY = Math.max(src.getMinY(), dst.getMinY());
        int maxY = Math.min((src.getMaxY() + 1), (dst.getMaxY() + 1)) - 1;
        if (maxY < minY) return;

        s.busy = true;
        String name = rl.getPath().replace('_', ' ');
        JOBS.add(new Job(p.getUUID(), src, dst, name, pairs, minY, maxY));
        com.trueoneabove.compat.DistantHorizonsCompat.busy(200 + 20 * pairs.size());
        for (int[] pr : pairs) {
            ChunkPos sp = new ChunkPos(pr[0], pr[1]);
            src.getChunkSource().addTicketWithRadius(TICKET, sp, 0);
            chunkState(dst, pr[2], pr[3], 0);
        }
        p.sendSystemMessage(Component.literal("§fThe Will of JayRSky reaches into §b" + name + "§f..."));
        sound(dst, s.pos, SoundEvents.WARDEN_SONIC_BOOM, 1.5F, 1.8F);
    }

    private static void chunkState(ServerLevel level, int cx, int cz, int state) {
        double x = cx * 16 + 8, z = cz * 16 + 8;
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                x, 64.0D, z, 256.0D, level.dimension())), new Packets.WillChunk(cx, cz, state));
    }

    public static void tick(MinecraftServer server) {
        if (!SESSIONS.isEmpty()) {
            Iterator<Map.Entry<UUID, Session>> it = SESSIONS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Session> e = it.next();
                Session s = e.getValue();
                s.age++;
                ServerPlayer owner = server.getPlayerList().getPlayer(e.getKey());
                if (owner == null || (!s.busy && s.age > SESSION_TICKS)) {
                    hole(s.level, e.getKey(), s.pos, s.lesser, false);
                    it.remove();
                    continue;
                }
                if (s.age % 40 == 1) sound(s.level, s.pos, SoundEvents.BEACON_AMBIENT, 1.5F, 1.8F);
                if ((s.age & 3) == 0) push(s, owner);
            }
        }
        if (JOBS.isEmpty()) return;
        long deadline = System.nanoTime() + BUDGET_NANOS;
        Job j = JOBS.get(0);
        if (step(j, deadline)) {
            JOBS.remove(0);
            finish(server, j);
        }
    }

    /** The white hole pours out: everything nearby (except the caster) is gently pushed away. */
    private static void push(Session s, ServerPlayer owner) {
        AABB box = new AABB(s.pos, s.pos).inflate(s.lesser ? 5.0D : 7.0D);
        for (Entity e : s.level.getEntitiesOfClass(Entity.class, box,
                e -> e != owner && !e.isSpectator() && !(e instanceof HangingEntity)
                        && !(e instanceof Player pl && TrueOneAboveMod.isTheOne(pl)))) {
            Vec3 away = e.position().add(0, e.getBbHeight() * 0.5D, 0).subtract(s.pos);
            double d = away.length();
            if (d < 1.0E-3D) continue;
            Vec3 v = away.scale(0.18D / d * (1.0D - Math.min(1.0D, d / 8.0D)) + 0.02D);
            e.setDeltaMovement(e.getDeltaMovement().add(v));
            e.hurtMarked = true;
        }
    }

    /** Copies as much as the time budget allows. Returns true once every chunk is done. */
    private static boolean step(Job j, long deadline) {
        while (j.idx < j.pairs.size()) {
            int[] pr = j.pairs.get(j.idx);
            ChunkPos sp = new ChunkPos(pr[0], pr[1]), tp = new ChunkPos(pr[2], pr[3]);
            j.src.getChunkSource().addTicketWithRadius(TICKET, sp, 0);
            j.dst.getChunkSource().addTicketWithRadius(TICKET, tp, 0);
            LevelChunk sc = j.src.getChunkSource().getChunkNow(sp.x(), sp.z());
            LevelChunk tc = j.dst.getChunkSource().getChunkNow(tp.x(), tp.z());
            if (sc == null || tc == null) return false; // still generating off-thread
            if (!copy(j, sc, tc, deadline)) return false;
            j.src.getChunkSource().removeTicketWithRadius(TICKET, sp, 0);
            j.dst.getChunkSource().removeTicketWithRadius(TICKET, tp, 0);
            chunkState(j.dst, tp.x(), tp.z(), 1);
            sound(j.dst, new Vec3(tp.getMiddleBlockX(), 80, tp.getMiddleBlockZ()), SoundEvents.AMETHYST_BLOCK_CHIME, 3.0F, 0.6F + 0.1F * j.idx);
            unstick(j.dst, tp);
            j.idx++;
            j.sy = Integer.MIN_VALUE;
            j.cursor = 0;
            if (System.nanoTime() > deadline) return j.idx >= j.pairs.size();
        }
        return true;
    }

    private static boolean copy(Job j, LevelChunk sc, LevelChunk tc, long deadline) {
        int minSy = j.minY >> 4, maxSy = j.maxY >> 4;
        if (j.sy == Integer.MIN_VALUE) { j.sy = minSy; j.cursor = 0; }
        int sbx = sc.getPos().getMinBlockX(), sbz = sc.getPos().getMinBlockZ();
        int tbx = tc.getPos().getMinBlockX(), tbz = tc.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos spos = new BlockPos.MutableBlockPos(), tpos = new BlockPos.MutableBlockPos();
        while (j.sy <= maxSy) {
            LevelChunkSection ss = sc.getSection(sc.getSectionIndexFromSectionY(j.sy));
            LevelChunkSection ts = tc.getSection(tc.getSectionIndexFromSectionY(j.sy));
            if (j.cursor == 0 && ss.hasOnlyAir() && ts.hasOnlyAir()) { j.sy++; continue; }
            int baseY = j.sy << 4;
            while (j.cursor < 4096) {
                int i = j.cursor++;
                int lx = i & 15, lz = (i >> 4) & 15, ly = i >> 8, y = baseY + ly;
                if (y >= j.minY && y <= j.maxY) {
                    BlockState want = ss.getBlockState(lx, ly, lz);
                    BlockState have = ts.getBlockState(lx, ly, lz);
                    tpos.set(tbx + lx, y, tbz + lz);
                    if (want != have) {
                        if (have.hasBlockEntity() && tc.getBlockEntity(tpos) instanceof Container c) c.clearContent();
                        j.dst.setBlock(tpos, want, FLAGS);
                        j.changed++;
                    }
                    if (want.hasBlockEntity()) {
                        BlockEntity from = sc.getBlockEntity(spos.set(sbx + lx, y, sbz + lz));
                        BlockEntity to = j.dst.getBlockEntity(tpos);
                        if (from != null && to != null) {
                            to.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, j.dst.registryAccess(), from.saveWithoutMetadata(j.dst.registryAccess())));
                            to.setChanged();
                            j.dst.sendBlockUpdated(tpos, want, want, 2);
                        }
                    }
                }
                if ((i & 255) == 255 && System.nanoTime() > deadline) return false;
            }
            j.sy++;
            j.cursor = 0;
        }
        return true;
    }

    /** Anyone left inside the new terrain is lifted onto its surface. */
    private static void unstick(ServerLevel level, ChunkPos cp) {
        for (ServerPlayer pl : level.players()) {
            if (pl.chunkPosition().equals(cp) && !level.noCollision(pl, pl.getBoundingBox().deflate(0.05D))) {
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pl.getBlockX(), pl.getBlockZ());
                pl.teleportTo(pl.getX(), top, pl.getZ());
                pl.fallDistance = 0.0F;
            }
        }
    }

    private static void finish(MinecraftServer server, Job j) {
        if (j.owner.equals(smokeId)) { verifySmoke(j); return; }
        Session s = SESSIONS.remove(j.owner);
        if (s != null) {
            hole(s.level, j.owner, s.pos, s.lesser, false);
            sound(s.level, s.pos, SoundEvents.PLAYER_LEVELUP, 2.0F, 0.6F);
            sound(s.level, s.pos, SoundEvents.BEACON_DEACTIVATE, 1.5F, 1.4F);
        }
        COOLDOWN.put(j.owner, (long) server.getTickCount());
        ServerPlayer owner = server.getPlayerList().getPlayer(j.owner);
        if (owner != null) {
            owner.sendSystemMessage(Component.literal("§fThe Will of JayRSky is done: §b" + j.srcName
                    + "§f now stands here §7(" + j.changed + " blocks)"));
        }
    }

    // ---- CI smoke test: copy two Nether chunks into the Overworld and verify them block by block

    private static UUID smokeId;
    public static int smokeState;
    public static String smokeReport = "";

    public static void startSmoke(MinecraftServer server) {
        ServerLevel src = server.getLevel(Level.NETHER), dst = server.overworld();
        if (src == null) { smokeState = 3; smokeReport = "no nether"; return; }
        smokeId = UUID.randomUUID();
        List<int[]> pairs = new ArrayList<>();
        pairs.add(new int[]{0, 0, 0, 0});
        pairs.add(new int[]{1, 0, 1, 0});
        int minY = Math.max(src.getMinY(), dst.getMinY());
        int maxY = Math.min((src.getMaxY() + 1), (dst.getMaxY() + 1)) - 1;
        JOBS.add(new Job(smokeId, src, dst, "smoke", pairs, minY, maxY));
        smokeState = 1;
    }

    private static void verifySmoke(Job j) {
        int bad = 0, checked = 0, reacted = 0;
        StringBuilder examples = new StringBuilder();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 32; x += 3) {
            for (int y = j.minY; y <= j.maxY; y += 7) {
                for (int z = 0; z < 16; z += 3) {
                    p.set(x, y, z);
                    checked++;
                    BlockState want = j.src.getBlockState(p), have = j.dst.getBlockState(p);
                    if (want == have) continue;
                    // air, cave air and void air are all just air
                    if (want.isAir() && have.isAir()) continue;
                    // the world is allowed to react after the copy: lava/water flow, fire, falling blocks
                    if (!want.getFluidState().isEmpty() || !have.getFluidState().isEmpty()
                            || want.getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock
                            || have.getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock
                            || want.getBlock() instanceof net.minecraft.world.level.block.FallingBlock
                            || have.isAir() && want.getBlock() instanceof net.minecraft.world.level.block.FallingBlock) {
                        reacted++;
                        continue;
                    }
                    bad++;
                    if (examples.length() < 300) examples.append(p.toShortString()).append(' ').append(want).append(" -> ").append(have).append("; ");
                }
            }
        }
        smokeReport = "changed=" + j.changed + " checked=" + checked + " reacted=" + reacted + " mismatched=" + bad + " " + examples;
        smokeState = bad == 0 && j.changed > 0 ? 2 : 3;
    }

    public static void forget(UUID id) { COOLDOWN.remove(id); }

    public static void reset() {
        SESSIONS.clear();
        JOBS.clear();
        COOLDOWN.clear();
    }
}
