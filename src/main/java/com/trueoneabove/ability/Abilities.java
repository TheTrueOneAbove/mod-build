package com.trueoneabove.ability;

import com.trueoneabove.Armor;
import com.trueoneabove.Packets;
import com.trueoneabove.Sfx;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Routes the Alt bind to whichever ability the caster chose, and runs every ability's server side. */
public final class Abilities {
    private Abilities() {}

    public static final int PRESS = 0, RELEASE = 1;
    /** Alt held longer than this is let go for you (a lost key-up packet can't charge forever). */
    private static final int MAX_HOLD = 1200;

    private static final Map<Ability, Power> POWERS = new EnumMap<>(Ability.class);

    private static final class Held {
        final Ability ability;
        int ticks;

        Held(Ability ability) { this.ability = ability; }
    }

    private static final Map<UUID, Held> HELD = new HashMap<>();
    private static final Map<UUID, long[]> COOLDOWN = new HashMap<>();

    static {
        register(Ability.SPATIAL_PATH, new SpatialPath());
        register(Ability.STONE_CANNON, new StoneCannon());
        register(Ability.SINGULARITY, new Singularity());
        register(Ability.EARTH_DRILL, new EarthDrill());
        register(Ability.SUPERNOVA, new Supernova());
        register(Ability.ATOMIC, new Atomic());
        register(Ability.FUGA, new Fuga());
        register(Ability.SILENT_GATE, new SilentGate());
        register(Ability.PURPLE, new Purple());
        register(Ability.BLOCK_DOMINION, new BlockDominion());
    }

    static void register(Ability a, Power p) { POWERS.put(a, p); }

    public static Power power(Ability a) { return POWERS.get(a); }

    /** Client -> server: Alt went down or up with this ability selected. */
    public static void input(ServerPlayer p, int id, int action) {
        Ability a = Ability.byId(id);
        if (a == Ability.GATE || !a.ready) return;
        Power pw = POWERS.get(a);
        if (pw == null) return;
        UUID u = p.getUUID();
        if (action == PRESS) {
            if (HELD.containsKey(u) || !p.isAlive() || p.isSpectator()) return;
            if (Armor.atlasPieces(p) <= 0) return;
            if (com.trueoneabove.Gate.isActive(u)) return;
            Held h = new Held(a);
            HELD.put(u, h);
            boolean ready = isReady(p, a);
            pw.press(p);
            // every ability's first moment sits on a rising swell (Atomic has its own riser)
            if (ready && a != Ability.ATOMIC) layer(p, Sfx.SWELL.get(), 1.3F, a);
        } else if (action == RELEASE) {
            Held h = HELD.remove(u);
            if (h != null) {
                POWERS.get(h.ability).release(p, h.ticks);
                // let go of a charge: a sub thump, a snap and glassy sparks falling away
                if (h.ticks >= 10 && h.ability != Ability.ATOMIC && h.ability != Ability.SPATIAL_PATH
                        && h.ability != Ability.SILENT_GATE && h.ability != Ability.PURPLE) {
                    layer(p, Sfx.IMPACT.get(), 1.6F, h.ability);
                    layer(p, Sfx.SHIMMER.get(), 0.9F, h.ability);
                }
            }
        }
    }

    public static void tick(MinecraftServer server) {
        if (!HELD.isEmpty()) {
            Iterator<Map.Entry<UUID, Held>> it = HELD.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Held> e = it.next();
                Held h = e.getValue();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p == null) { it.remove(); continue; }
                h.ticks++;
                Power pw = POWERS.get(h.ability);
                if (!p.isAlive() || Armor.atlasPieces(p) <= 0 || h.ticks > MAX_HOLD) {
                    it.remove();
                    pw.release(p, h.ticks);
                    continue;
                }
                pw.hold(p, h.ticks);
            }
        }
        for (Power pw : POWERS.values()) pw.tick(server);
        Carve.tick();
    }

    /** Ticks Alt has been down with this ability (0 = not held). */
    public static int held(Player p, Ability a) {
        Held h = HELD.get(p.getUUID());
        return h != null && h.ability == a ? h.ticks : 0;
    }

    public static boolean protects(Player p, DamageSource src) {
        for (Power pw : POWERS.values()) if (pw.protects(p, src)) return true;
        return false;
    }

    public static void forget(UUID id) {
        HELD.remove(id);
        COOLDOWN.remove(id);
        for (Power pw : POWERS.values()) pw.forget(id);
    }

    public static void stopping(MinecraftServer server) {
        HELD.clear();
        for (Power pw : POWERS.values()) {
            try {
                pw.stopping(server);
            } catch (RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().error("TheTrueOneAbove: ability cleanup failed", e);
            }
        }
    }

    public static void reset() {
        HELD.clear();
        COOLDOWN.clear();
        for (Power pw : POWERS.values()) pw.reset();
        Carve.reset();
    }

    // ------------------------------------------------------------------ helpers for the powers

    /** The premium sound layer under an ability, pitched a little differently for each so they don't all read the same. */
    private static void layer(ServerPlayer p, net.minecraft.sounds.SoundEvent ev, float vol, Ability a) {
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), ev, SoundSource.PLAYERS, vol, 0.92F + 0.025F * (a.ordinal() % 7));
    }

    /** Silent version of ready(): no cooldown message. */
    private static boolean isReady(ServerPlayer p, Ability a) {
        long[] cd = COOLDOWN.get(p.getUUID());
        return cd == null || cd[a.ordinal()] - p.server.getTickCount() <= 0;
    }

    /** True if the ability is ready; otherwise tells the player how long is left. */
    public static boolean ready(ServerPlayer p, Ability a) {
        long[] cd = COOLDOWN.get(p.getUUID());
        if (cd == null) return true;
        long left = cd[a.ordinal()] - p.server.getTickCount();
        if (left <= 0) return true;
        p.displayClientMessage(Component.literal("§7" + a.title + ": " + String.format(java.util.Locale.ROOT, "%.1f", left / 20.0) + "s"), true);
        return false;
    }

    public static void cooldown(ServerPlayer p, Ability a, int ticks) {
        long[] cd = COOLDOWN.computeIfAbsent(p.getUUID(), k -> new long[Ability.values().length]);
        cd[a.ordinal()] = p.server.getTickCount() + (long) ticks;
    }

    public static PacketDistributor.PacketTarget near(ServerLevel level, Vec3 at, double r) {
        return PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(at.x, at.y, at.z, r, level.dimension()));
    }

    /** Effects for everyone within r blocks of at. */
    public static void fx(ServerLevel level, Vec3 at, double r, Packets.AbilityFx m) {
        TrueOneAboveMod.PACKET_HANDLER.send(near(level, at, r), m);
    }
}
