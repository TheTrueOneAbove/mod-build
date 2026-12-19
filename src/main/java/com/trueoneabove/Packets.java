package com.trueoneabove;

import com.trueoneabove.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

public final class Packets {
    private Packets() {}

    public static void register(SimpleChannel ch) {
        ch.registerMessage(0, RealityPunch.class, RealityPunch::encode, RealityPunch::decode,
                RealityPunch::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(1, Ascend.class, Ascend::encode, Ascend::decode,
                Ascend::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(2, RealityBreak.class, RealityBreak::encode, RealityBreak::decode,
                RealityBreak::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(3, SetDestination.class, SetDestination::encode, SetDestination::decode,
                SetDestination::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(4, DomainCast.class, DomainCast::encode, DomainCast::decode,
                DomainCast::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(5, DomainStart.class, DomainStart::encode, DomainStart::decode,
                DomainStart::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(7, Spaghetti.class, Spaghetti::encode, Spaghetti::decode,
                Spaghetti::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(26, JayRSkyBoss.class, (m, b) -> {}, b -> new JayRSkyBoss(), JayRSkyBoss::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(27, FlarialForm.class, (m, b) -> b.writeBoolean(m.stand), b -> new FlarialForm(b.readBoolean()), FlarialForm::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(28, FlarialCast.class, FlarialCast::encode, FlarialCast::decode, FlarialCast::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(29, FlarialPunch.class, (m, b) -> b.writeBoolean(m.ora), b -> new FlarialPunch(b.readBoolean()), FlarialPunch::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(30, GodForm.class, (m, b) -> {}, b -> new GodForm(), GodForm::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(31, GodCast.class, (m, b) -> b.writeUtf(m.id, 64), b -> new GodCast(b.readUtf(64)), GodCast::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(32, GodState.class, (m, b) -> { b.writeUUID(m.id); b.writeBoolean(m.on); }, b -> new GodState(b.readUUID(), b.readBoolean()),
                GodState::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(8, WillCast.class, (m, b) -> {}, b -> new WillCast(), WillCast::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(9, WillMenu.class, WillMenu::encode, WillMenu::decode, WillMenu::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(10, WillBring.class, WillBring::encode, WillBring::decode, WillBring::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(11, WillClose.class, (m, b) -> {}, b -> new WillClose(), WillClose::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(12, WhiteHole.class, WhiteHole::encode, WhiteHole::decode, WhiteHole::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(13, WillChunk.class, WillChunk::encode, WillChunk::decode, WillChunk::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(14, Cut.class, Cut::encode, Cut::decode, Cut::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(18, GateCast.class, (m, b) -> {}, b -> new GateCast(), GateCast::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(19, GateStart.class, GateStart::encode, GateStart::decode, GateStart::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(20, GateTarget.class, GateTarget::encode, GateTarget::decode, GateTarget::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(22, GateFinale.class, GateFinale::encode, GateFinale::decode, GateFinale::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(23, GateCommand.class, (m, b) -> {}, b -> new GateCommand(), GateCommand::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(24, GateGo.class, (m, b) -> b.writeUUID(m.caster), b -> new GateGo(b.readUUID()), GateGo::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(25, GateVictims.class, GateVictims::encode, GateVictims::decode, GateVictims::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(21, GateEnd.class, (m, b) -> b.writeUUID(m.caster), b -> new GateEnd(b.readUUID()), GateEnd::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(17, BelowSync.class, BelowSync::encode, BelowSync::decode, BelowSync::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(16, Debris.class, Debris::encode, Debris::decode, Debris::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ch.registerMessage(15, CutRequest.class, (m, b) -> {}, b -> new CutRequest(), CutRequest::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ch.registerMessage(6, Empower.class, Empower::encode, Empower::decode,
                Empower::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    // ------------------------------------------------------------ the Gate of Babylon

    /** Client -> server: Alt three times in Atlas armor. */
    public static class GateCast {
        public static void handle(GateCast m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> { ServerPlayer p = ctx.get().getSender(); if (p != null) Gate.cast(p); });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Client -> server: the caster right-clicked (or pressed Alt) while their Gate waits: unleash the swords. */
    public static class GateCommand {
        public static void handle(GateCommand m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> { ServerPlayer p = ctx.get().getSender(); if (p != null) Gate.command(p); });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: a waiting Gate was unleashed (the story clock runs again). */
    public static class GateGo {
        public final UUID caster;

        public GateGo(UUID caster) { this.caster = caster; }

        public static void handle(GateGo m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.trueoneabove.client.GateClient.onGo(m.caster)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: a Gate opened. Everything the clients draw follows from this, the target and the clock. */
    public static class GateStart {
        public final UUID caster;
        public final int casterId, targetId;
        public final long seed;
        public final double x, y, z, ax, ay, az;
        public final float yaw;
        /** How long the Gate waits for its caster's word before it fires on its own (0: it doesn't wait). */
        public final int waitTicks;

        public GateStart(UUID caster, int casterId, long seed, double x, double y, double z, float yaw,
                         int targetId, double ax, double ay, double az, int waitTicks) {
            this.caster = caster; this.casterId = casterId; this.seed = seed; this.x = x; this.y = y; this.z = z;
            this.yaw = yaw; this.targetId = targetId; this.ax = ax; this.ay = ay; this.az = az; this.waitTicks = waitTicks;
        }

        public static void encode(GateStart m, FriendlyByteBuf b) {
            b.writeUUID(m.caster); b.writeVarInt(m.casterId); b.writeLong(m.seed);
            b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); b.writeFloat(m.yaw);
            b.writeInt(m.targetId); b.writeDouble(m.ax); b.writeDouble(m.ay); b.writeDouble(m.az);
            b.writeVarInt(m.waitTicks);
        }

        public static GateStart decode(FriendlyByteBuf b) {
            return new GateStart(b.readUUID(), b.readVarInt(), b.readLong(), b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readFloat(), b.readInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt());
        }

        public static void handle(GateStart m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.trueoneabove.client.GateClient.onStart(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: who the Gate is firing at now (entity id, -1 for none) and where. */
    public static class GateTarget {
        public final UUID caster;
        public final int targetId;
        public final double x, y, z;

        public GateTarget(UUID caster, int targetId, double x, double y, double z) {
            this.caster = caster; this.targetId = targetId; this.x = x; this.y = y; this.z = z;
        }

        public static void encode(GateTarget m, FriendlyByteBuf b) {
            b.writeUUID(m.caster); b.writeInt(m.targetId); b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z);
        }

        public static GateTarget decode(FriendlyByteBuf b) {
            return new GateTarget(b.readUUID(), b.readInt(), b.readDouble(), b.readDouble(), b.readDouble());
        }

        public static void handle(GateTarget m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.trueoneabove.client.GateClient.onTarget(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: who else the rain of small swords is hitting (entity ids; never the opponent). */
    public static class GateVictims {
        public final UUID caster;
        public final int[] ids;

        public GateVictims(UUID caster, int[] ids) {
            this.caster = caster; this.ids = ids;
        }

        public static void encode(GateVictims m, FriendlyByteBuf b) {
            b.writeUUID(m.caster);
            b.writeVarInt(m.ids.length);
            for (int id : m.ids) b.writeVarInt(id);
        }

        public static GateVictims decode(FriendlyByteBuf b) {
            UUID caster = b.readUUID();
            int n = Math.min(b.readVarInt(), 64);
            int[] ids = new int[n];
            for (int i = 0; i < n; i++) ids[i] = b.readVarInt();
            return new GateVictims(caster, ids);
        }

        public static void handle(GateVictims m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.trueoneabove.client.GateClient.onVictims(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: where the last sword will strike, and the crater it leaves there (radius 0: none). */
    public static class GateFinale {
        public final UUID caster;
        public final double x, y, z;
        public final int radius, depth;

        public GateFinale(UUID caster, double x, double y, double z, int radius, int depth) {
            this.caster = caster; this.x = x; this.y = y; this.z = z; this.radius = radius; this.depth = depth;
        }

        public static void encode(GateFinale m, FriendlyByteBuf b) {
            b.writeUUID(m.caster); b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z);
            b.writeVarInt(m.radius); b.writeVarInt(m.depth);
        }

        public static GateFinale decode(FriendlyByteBuf b) {
            return new GateFinale(b.readUUID(), b.readDouble(), b.readDouble(), b.readDouble(),
                    Math.min(b.readVarInt(), 64), Math.min(b.readVarInt(), 64));
        }

        public static void handle(GateFinale m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.trueoneabove.client.GateClient.onFinale(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: the Gate closed (time's up, or the caster died or left). */
    public static class GateEnd {
        public final UUID caster;

        public GateEnd(UUID caster) { this.caster = caster; }

        public static void handle(GateEnd m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.trueoneabove.client.GateClient.onEnd(m.caster)));
            ctx.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------ /below

    /** Server -> client: who TheTrueOneAbove has granted their power to. */
    public static class BelowSync {
        public final List<UUID> ids, awake;

        public BelowSync(List<UUID> ids, List<UUID> awake) { this.ids = ids; this.awake = awake; }

        private static void write(List<UUID> l, FriendlyByteBuf b) {
            b.writeVarInt(l.size());
            for (UUID id : l) b.writeUUID(id);
        }

        private static List<UUID> read(FriendlyByteBuf b) {
            int n = Math.min(b.readVarInt(), 1024);
            List<UUID> ids = new ArrayList<>(n);
            for (int i = 0; i < n; i++) ids.add(b.readUUID());
            return ids;
        }

        public static void encode(BelowSync m, FriendlyByteBuf b) { write(m.ids, b); write(m.awake, b); }

        public static BelowSync decode(FriendlyByteBuf b) { return new BelowSync(read(b), read(b)); }

        public static void handle(BelowSync m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> Below.setClient(m.ids, m.awake));
            ctx.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------ black hole debris

    /**
     * Server -> clients: these blocks were just torn out of the ground by a black hole at (x, y, z). Clients
     * animate them flying in; no entities exist on the server, so this costs one small packet per tick.
     */
    public static class Debris {
        public final double x, y, z;
        public final float captureR;
        public final long[] pos;
        public final int[] state;

        public Debris(double x, double y, double z, float captureR, long[] pos, int[] state) {
            this.x = x; this.y = y; this.z = z; this.captureR = captureR; this.pos = pos; this.state = state;
        }

        public static void encode(Debris m, FriendlyByteBuf b) {
            b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); b.writeFloat(m.captureR);
            b.writeVarInt(m.pos.length);
            for (int i = 0; i < m.pos.length; i++) { b.writeLong(m.pos[i]); b.writeVarInt(m.state[i]); }
        }

        public static Debris decode(FriendlyByteBuf b) {
            double x = b.readDouble(), y = b.readDouble(), z = b.readDouble();
            float r = b.readFloat();
            int n = Math.min(b.readVarInt(), 64);
            long[] pos = new long[n];
            int[] st = new int[n];
            for (int i = 0; i < n; i++) { pos[i] = b.readLong(); st[i] = b.readVarInt(); }
            return new Debris(x, y, z, r, pos, st);
        }

        public static void handle(Debris m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onDebris(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------ cutting the universe

    /** Client -> server: Right Shift with a Flarial / Atlas sword in hand. */
    public static class CutRequest {
        public static void handle(CutRequest m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> { ServerPlayer p = ctx.get().getSender(); if (p != null) UniverseCut.request(p); });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: the universe was cut along this plane (origin, forward, slash axis). kind 2 = TheTrueOneAbove. */
    public static class Cut {
        public final UUID owner;
        public final int kind;
        public final double ox, oy, oz;
        public final float fx, fy, fz, ax, ay, az, len, h;

        public Cut(UUID owner, int kind, net.minecraft.world.phys.Vec3 o, net.minecraft.world.phys.Vec3 f,
                   net.minecraft.world.phys.Vec3 a, float len, float h) {
            this(owner, kind, o.x, o.y, o.z, (float) f.x, (float) f.y, (float) f.z, (float) a.x, (float) a.y, (float) a.z, len, h);
        }

        public Cut(UUID owner, int kind, double ox, double oy, double oz, float fx, float fy, float fz,
                   float ax, float ay, float az, float len, float h) {
            this.owner = owner; this.kind = kind; this.ox = ox; this.oy = oy; this.oz = oz;
            this.fx = fx; this.fy = fy; this.fz = fz; this.ax = ax; this.ay = ay; this.az = az; this.len = len; this.h = h;
        }

        public static void encode(Cut m, FriendlyByteBuf b) {
            b.writeUUID(m.owner); b.writeByte(m.kind);
            b.writeDouble(m.ox); b.writeDouble(m.oy); b.writeDouble(m.oz);
            b.writeFloat(m.fx); b.writeFloat(m.fy); b.writeFloat(m.fz);
            b.writeFloat(m.ax); b.writeFloat(m.ay); b.writeFloat(m.az);
            b.writeFloat(m.len); b.writeFloat(m.h);
        }

        public static Cut decode(FriendlyByteBuf b) {
            return new Cut(b.readUUID(), b.readByte(), b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(),
                    b.readFloat(), b.readFloat());
        }

        public static void handle(Cut m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onCut(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------ The Will of JayRSky

    /** Client -> server: become Flarial (or summon him as your Stand), or leave the form. */
    public static class FlarialForm {
        final boolean stand;
        public FlarialForm(boolean stand) { this.stand = stand; }
        public static void handle(FlarialForm m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> { ServerPlayer p = ctx.get().getSender(); if (p != null) com.trueoneabove.FlarialForm.toggle(p, m.stand); });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Client -> server: an attack picked on the Flarial wheel (the server checks the id). */
    public static class FlarialCast {
        final String id;
        final boolean hard;
        public FlarialCast(String id, boolean hard) { this.id = id; this.hard = hard; }
        static void encode(FlarialCast m, FriendlyByteBuf b) { b.writeUtf(m.id, 64); b.writeBoolean(m.hard); }
        static FlarialCast decode(FriendlyByteBuf b) { return new FlarialCast(b.readUtf(64), b.readBoolean()); }
        public static void handle(FlarialCast m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> { ServerPlayer p = ctx.get().getSender(); if (p != null) com.trueoneabove.FlarialForm.cast(p, m.id, m.hard); });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Client -> server: become God, or leave the form. */
    public static class GodForm {
        public static void handle(GodForm m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> { ServerPlayer p = ctx.get().getSender(); if (p != null) com.trueoneabove.GodForm.toggle(p); });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Client -> server: an act picked on the God wheel (the server checks the id). */
    public static class GodCast {
        final String id;
        public GodCast(String id) { this.id = id; }
        public static void handle(GodCast m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> { ServerPlayer p = ctx.get().getSender(); if (p != null) com.trueoneabove.GodForm.cast(p, m.id); });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> client: who wears God's body. */
    public static class GodState {
        final UUID id;
        final boolean on;
        public GodState(UUID id, boolean on) { this.id = id; this.on = on; }
        public static void handle(GodState m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.trueoneabove.client.GodBody.set(m.id, m.on)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static class FlarialPunch {
        final boolean ora;
        public FlarialPunch(boolean ora) { this.ora = ora; }
        public static void handle(FlarialPunch m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> { ServerPlayer p = ctx.get().getSender(); if (p != null) com.trueoneabove.FlarialForm.punch(p, m.ora); });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class JayRSkyBoss {
        public static void handle(JayRSkyBoss m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> { ServerPlayer p = ctx.get().getSender(); if (p != null) com.trueoneabove.JayRSkyBoss.summon(p); });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class WillCast {
        public static void handle(WillCast m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> { ServerPlayer p = ctx.get().getSender(); if (p != null) Will.cast(p); });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Client -> server: the Will menu was closed without choosing. */
    public static class WillClose {
        public static void handle(WillClose m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> { ServerPlayer p = ctx.get().getSender(); if (p != null) Will.close(p); });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> caster: open the Will menu with these dimensions. */
    public static class WillMenu {
        public final boolean full;
        public final List<String> dims;

        public WillMenu(boolean full, List<String> dims) { this.full = full; this.dims = dims; }

        public static void encode(WillMenu m, FriendlyByteBuf b) {
            b.writeBoolean(m.full);
            b.writeVarInt(m.dims.size());
            for (String s : m.dims) b.writeUtf(s, 256);
        }

        public static WillMenu decode(FriendlyByteBuf b) {
            boolean full = b.readBoolean();
            int n = Math.min(b.readVarInt(), 512);
            List<String> d = new ArrayList<>(n);
            for (int i = 0; i < n; i++) d.add(b.readUtf(256));
            return new WillMenu(full, d);
        }

        public static void handle(WillMenu m, Supplier<NetworkEvent.Context> ctx) {
            final boolean full = m.full;
            final List<String> dims = m.dims;
            ctx.get().enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onWillMenu(full, dims)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Client -> server: bring this dimension's land here. */
    public static class WillBring {
        public final String dim;
        public final int radius;
        public final boolean spawn;

        public WillBring(String dim, int radius, boolean spawn) { this.dim = dim; this.radius = radius; this.spawn = spawn; }

        public static void encode(WillBring m, FriendlyByteBuf b) { b.writeUtf(m.dim, 256); b.writeVarInt(m.radius); b.writeBoolean(m.spawn); }

        public static WillBring decode(FriendlyByteBuf b) { return new WillBring(b.readUtf(256), b.readVarInt(), b.readBoolean()); }

        public static void handle(WillBring m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) Will.bring(p, m.dim, m.radius, m.spawn);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: a white hole opened (active) or closed. */
    public static class WhiteHole {
        public final UUID owner;
        public final double x, y, z;
        public final boolean lesser, active;

        public WhiteHole(UUID owner, double x, double y, double z, boolean lesser, boolean active) {
            this.owner = owner; this.x = x; this.y = y; this.z = z; this.lesser = lesser; this.active = active;
        }

        public static void encode(WhiteHole m, FriendlyByteBuf b) {
            b.writeUUID(m.owner); b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z);
            b.writeBoolean(m.lesser); b.writeBoolean(m.active);
        }

        public static WhiteHole decode(FriendlyByteBuf b) {
            return new WhiteHole(b.readUUID(), b.readDouble(), b.readDouble(), b.readDouble(), b.readBoolean(), b.readBoolean());
        }

        public static void handle(WhiteHole m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ClientHooks.onWhiteHole(m.owner, m.x, m.y, m.z, m.lesser, m.active)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: chunk is about to be reshaped (0) or has been (1). */
    public static class WillChunk {
        public final int cx, cz, state;

        public WillChunk(int cx, int cz, int state) { this.cx = cx; this.cz = cz; this.state = state; }

        public static void encode(WillChunk m, FriendlyByteBuf b) { b.writeInt(m.cx); b.writeInt(m.cz); b.writeByte(m.state); }

        public static WillChunk decode(FriendlyByteBuf b) { return new WillChunk(b.readInt(), b.readInt(), b.readByte()); }

        public static void handle(WillChunk m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ClientHooks.onWillChunk(m.cx, m.cz, m.state)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: this entity is being spaghettified into the rift at x/y/z. */
    public static class Spaghetti {
        public final int id, ticks;
        public final double x, y, z;

        public Spaghetti(int id, double x, double y, double z, int ticks) {
            this.id = id; this.x = x; this.y = y; this.z = z; this.ticks = ticks;
        }

        public static void encode(Spaghetti m, FriendlyByteBuf b) {
            b.writeVarInt(m.id); b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); b.writeVarInt(m.ticks);
        }

        public static Spaghetti decode(FriendlyByteBuf b) {
            return new Spaghetti(b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt());
        }

        public static void handle(Spaghetti m, Supplier<NetworkEvent.Context> ctx) {
            final int id = m.id, ticks = m.ticks;
            final double x = m.x, y = m.y, z = m.z;
            ctx.get().enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onSpaghetti(id, x, y, z, ticks)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: this player gained (ticks > 0) or lost (ticks = 0) borrowed authority. kind -1 = no burst. */
    public static class Empower {
        public final UUID id;
        public final int kind, ticks;

        public Empower(UUID id, int kind, int ticks) { this.id = id; this.kind = kind; this.ticks = ticks; }

        public static void encode(Empower m, FriendlyByteBuf b) { b.writeUUID(m.id); b.writeVarInt(m.kind + 1); b.writeVarInt(m.ticks); }

        public static Empower decode(FriendlyByteBuf b) { return new Empower(b.readUUID(), b.readVarInt() - 1, b.readVarInt()); }

        public static void handle(Empower m, Supplier<NetworkEvent.Context> ctx) {
            final UUID id = m.id;
            final int kind = m.kind, ticks = m.ticks;
            ctx.get().enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onEmpower(id, kind, ticks)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Client -> server: Crouch + Right Shift. */
    public static class DomainCast {
        public static void encode(DomainCast m, FriendlyByteBuf b) {}

        public static DomainCast decode(FriendlyByteBuf b) { return new DomainCast(); }

        public static void handle(DomainCast m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) Domain.start(p);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: a domain opened here. */
    public static class DomainStart {
        public final UUID caster;
        public final double x, y, z;
        public final int duration;

        public DomainStart(UUID caster, double x, double y, double z, int duration) {
            this.caster = caster; this.x = x; this.y = y; this.z = z; this.duration = duration;
        }

        public static void encode(DomainStart m, FriendlyByteBuf b) {
            b.writeUUID(m.caster); b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); b.writeVarInt(m.duration);
        }

        public static DomainStart decode(FriendlyByteBuf b) {
            return new DomainStart(b.readUUID(), b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt());
        }

        public static void handle(DomainStart m, Supplier<NetworkEvent.Context> ctx) {
            final UUID id = m.caster;
            final double x = m.x, y = m.y, z = m.z;
            final int dur = m.duration;
            ctx.get().enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onDomain(id, x, y, z, dur)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Client -> server: which dimension the chosen player's rifts lead to ("" = automatic). */
    public static class SetDestination {
        public final String dim;

        public SetDestination(String dim) { this.dim = dim == null ? "" : dim; }

        public static void encode(SetDestination m, FriendlyByteBuf b) { b.writeUtf(m.dim, 128); }

        public static SetDestination decode(FriendlyByteBuf b) { return new SetDestination(b.readUtf(128)); }

        public static void handle(SetDestination m, Supplier<NetworkEvent.Context> ctx) {
            final String dim = m.dim;
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null && TrueOneAboveMod.isChosen(p)) Wonderland.choose(p.getUUID(), dim);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Client -> server: Right Shift pressed. */
    public static class RealityPunch {
        public static void encode(RealityPunch m, FriendlyByteBuf b) {}

        public static RealityPunch decode(FriendlyByteBuf b) { return new RealityPunch(); }

        public static void handle(RealityPunch m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) Reality.punch(p);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: this player is ascending. */
    public static class Ascend {
        public final UUID id;
        public final int duration;

        public Ascend(UUID id, int duration) { this.id = id; this.duration = duration; }

        public static void encode(Ascend m, FriendlyByteBuf b) { b.writeUUID(m.id); b.writeVarInt(m.duration); }

        public static Ascend decode(FriendlyByteBuf b) { return new Ascend(b.readUUID(), b.readVarInt()); }

        public static void handle(Ascend m, Supplier<NetworkEvent.Context> ctx) {
            final UUID id = m.id;
            final int duration = m.duration;
            ctx.get().enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onAscend(id, duration)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Server -> clients: reality tore open at this position. */
    public static class RealityBreak {
        public final double x, y, z;
        public final UUID puncher;
        /** 0 = TheTrueOneAbove's rift, 1 = lesser rift. */
        public final int size;
        /** Visual scale (1 = TheTrueOneAbove's rift). */
        public final float scale;

        public RealityBreak(double x, double y, double z, UUID puncher, int size, float scale) {
            this.x = x; this.y = y; this.z = z; this.puncher = puncher; this.size = size; this.scale = scale;
        }

        public static void encode(RealityBreak m, FriendlyByteBuf b) {
            b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); b.writeUUID(m.puncher); b.writeByte(m.size);
            b.writeFloat(m.scale);
        }

        public static RealityBreak decode(FriendlyByteBuf b) {
            return new RealityBreak(b.readDouble(), b.readDouble(), b.readDouble(), b.readUUID(), b.readByte(), b.readFloat());
        }

        public static void handle(RealityBreak m, Supplier<NetworkEvent.Context> ctx) {
            final double x = m.x, y = m.y, z = m.z;
            final UUID who = m.puncher;
            final int size = m.size;
            final float scale = m.scale;
            ctx.get().enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onRealityBreak(x, y, z, who, size, scale)));
            ctx.get().setPacketHandled(true);
        }
    }
}
