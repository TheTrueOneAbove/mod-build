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
import com.trueoneabove.net.PacketDistributor;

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
    /** Whether TheTrueOneAbove's own account has said "Let there be light" in this world: until then it holds no power. */
    private static final Set<UUID> AWAKE_SERVER = new HashSet<>();
    private static final Set<UUID> AWAKE_CLIENT = ConcurrentHashMap.newKeySet();
    /** What the client was told. Separate from the server's set (singleplayer runs both in one game). */
    private static final Set<UUID> CLIENT = ConcurrentHashMap.newKeySet();
    /** Whether each granted player held the power last tick, to notice them putting the armor on or off. */
    private static final Map<UUID, Boolean> HAD = new HashMap<>();

    public static boolean granted(Player p) {
        return p != null && (p.level().isClientSide() ? CLIENT : SERVER).contains(p.getUUID());
    }

    /** The account itself has been woken (by saying "Let there be light"). */
    public static boolean awake(Player p) {
        return p != null && (p.level().isClientSide() ? AWAKE_CLIENT : AWAKE_SERVER).contains(p.getUUID());
    }

    // ------------------------------------------------------------------ saved with the world

    private static final class Data extends SavedData {
        final Set<UUID> ids = new HashSet<>(), awake = new HashSet<>();

        static Data load(CompoundTag tag) {
            Data d = new Data();
            for (Tag t : tag.getListOrEmpty("granted")) d.ids.add(Compat.uuid(t));
            for (Tag t : tag.getListOrEmpty("awake")) d.awake.add(Compat.uuid(t));
            return d;
        }

        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (UUID id : ids) list.add(Compat.uuidTag(id));
            tag.put("granted", list);
            ListTag a = new ListTag();
            for (UUID id : awake) a.add(Compat.uuidTag(id));
            tag.put("awake", a);
            return tag;
        }
    }

    private static final net.minecraft.world.level.saveddata.SavedDataType<Data> TYPE =
            Compat.savedData("below", Data::new, Data::load, Data::save);

    private static Data data(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public static void load(MinecraftServer server) {
        SERVER.clear();
        SERVER.addAll(data(server).ids);
        AWAKE_SERVER.clear();
        AWAKE_SERVER.addAll(data(server).awake);
    }

    /** Wakes the account's power in this world; false if it already was. */
    public static boolean awaken(MinecraftServer server, UUID id) {
        Data d = data(server);
        if (!d.awake.add(id)) return false;
        d.setDirty();
        AWAKE_SERVER.add(id);
        syncAll();
        return true;
    }

    public static void reset() {
        SERVER.clear();
        AWAKE_SERVER.clear();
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
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.ALL.noArg(), new Packets.BelowSync(new ArrayList<>(SERVER), new ArrayList<>(AWAKE_SERVER)));
    }

    public static void syncTo(ServerPlayer sp) {
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> sp), new Packets.BelowSync(new ArrayList<>(SERVER), new ArrayList<>(AWAKE_SERVER)));
    }

    /** Client side: the server's list arrived. */
    public static void setClient(List<UUID> ids, List<UUID> awake) {
        CLIENT.clear();
        CLIENT.addAll(ids);
        AWAKE_CLIENT.clear();
        AWAKE_CLIENT.addAll(awake);
    }

    // ------------------------------------------------------------------ putting the armor on and off

    public static void tick(ServerPlayer sp) {
        if (SERVER.isEmpty() || !SERVER.contains(sp.getUUID()) || TrueOneAboveMod.isTheAccount(sp)) return;
        boolean now = TrueOneAboveMod.isTheOne(sp);
        Boolean before = HAD.put(sp.getUUID(), now);
        if (before == null || before == now) return;
        var level = sp.level();
        if (now) {
            level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.5F, 0.8F);
            sp.sendSystemMessage(Component.literal("§f§lYou hold the power of TheTrueOneAbove."));
        } else {
            Powers.stripBuffs(sp);
            if (sp.isCreative() && !sp.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) sp.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.2F, 0.8F);
            sp.sendSystemMessage(Component.literal("§7§oThe power of TheTrueOneAbove leaves with the armor."));
        }
    }
}
