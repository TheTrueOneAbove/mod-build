package com.trueoneabove;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * /below (player): TheTrueOneAbove lets someone else hold their power. A granted player is TheTrueOneAbove (every
 * ability, invulnerable, the white light) for as long as they wear any Flarial or Atlas armor; take it off and
 * they're themselves again. Saved with the world, and synced to every client (abilities are checked there too).
 */
public final class Below {
    private Below() {}

    private static final Set<UUID> SERVER = new HashSet<>();
    /** What the client was told. Separate from the server's set (singleplayer runs both in one game). */
    private static final Set<UUID> CLIENT = ConcurrentHashMap.newKeySet();
    /** Whether each granted player held the power last tick, to notice them putting the armor on or off. */
    private static final Map<UUID, Boolean> HAD = new HashMap<>();

    public static boolean granted(Player p) {
        return p != null && (p.level().isClientSide ? CLIENT : SERVER).contains(p.getUUID());
    }

    // ------------------------------------------------------------------ saved with the world

    private static final class Data extends SavedData {
        final Set<UUID> ids = new HashSet<>();

        static Data load(CompoundTag tag) {
            Data d = new Data();
            for (Tag t : tag.getList("granted", Tag.TAG_INT_ARRAY)) d.ids.add(NbtUtils.loadUUID(t));
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (UUID id : ids) list.add(NbtUtils.createUUID(id));
            tag.put("granted", list);
            return tag;
        }
    }

    private static Data data(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Data::load, Data::new, "trueoneabove_below");
    }

    public static void load(MinecraftServer server) {
        SERVER.clear();
        SERVER.addAll(data(server).ids);
    }

    public static void reset() {
        SERVER.clear();
        HAD.clear();
    }

    public static void forget(UUID id) { HAD.remove(id); }

    public static boolean grant(MinecraftServer server, UUID id) {
        Data d = data(server);
        if (!d.ids.add(id)) return false;
        d.setDirty();
        SERVER.add(id);
        syncAll();
        return true;
    }

    public static boolean revoke(MinecraftServer server, UUID id) {
        Data d = data(server);
        if (!d.ids.remove(id)) return false;
        d.setDirty();
        SERVER.remove(id);
        syncAll();
        return true;
    }

    public static List<UUID> list() { return new ArrayList<>(SERVER); }

    // ------------------------------------------------------------------ syncing

    private static void syncAll() {
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.ALL.noArg(), new Packets.BelowSync(new ArrayList<>(SERVER)));
    }

    public static void syncTo(ServerPlayer sp) {
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> sp), new Packets.BelowSync(new ArrayList<>(SERVER)));
    }

    /** Client side: the server's list arrived. */
    public static void setClient(List<UUID> ids) {
        CLIENT.clear();
        CLIENT.addAll(ids);
    }

    // ------------------------------------------------------------------ putting the armor on and off

    public static void tick(ServerPlayer sp) {
        if (SERVER.isEmpty() || !SERVER.contains(sp.getUUID()) || TrueOneAboveMod.isTheAccount(sp)) return;
        boolean now = TrueOneAboveMod.isTheOne(sp);
        Boolean before = HAD.put(sp.getUUID(), now);
        if (before == null || before == now) return;
        var level = sp.serverLevel();
        if (now) {
            level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.5F, 0.8F);
            sp.sendSystemMessage(Component.literal("§f§lYou hold the power of TheTrueOneAbove."));
        } else {
            Powers.stripBuffs(sp);
            if (sp.isCreative() && !sp.hasPermissions(2)) sp.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.2F, 0.8F);
            sp.sendSystemMessage(Component.literal("§7§oThe power of TheTrueOneAbove leaves with the armor."));
        }
    }
}
