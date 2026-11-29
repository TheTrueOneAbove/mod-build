package com.trueoneabove;

import com.trueoneabove.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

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
        ch.registerMessage(6, Empower.class, Empower::encode, Empower::decode,
                Empower::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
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
        public final boolean lesser;

        public RealityBreak(double x, double y, double z, UUID puncher, boolean lesser) {
            this.x = x; this.y = y; this.z = z; this.puncher = puncher; this.lesser = lesser;
        }

        public static void encode(RealityBreak m, FriendlyByteBuf b) {
            b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); b.writeUUID(m.puncher); b.writeBoolean(m.lesser);
        }

        public static RealityBreak decode(FriendlyByteBuf b) {
            return new RealityBreak(b.readDouble(), b.readDouble(), b.readDouble(), b.readUUID(), b.readBoolean());
        }

        public static void handle(RealityBreak m, Supplier<NetworkEvent.Context> ctx) {
            final double x = m.x, y = m.y, z = m.z;
            final UUID who = m.puncher;
            final boolean lesser = m.lesser;
            ctx.get().enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onRealityBreak(x, y, z, who, lesser)));
            ctx.get().setPacketHandled(true);
        }
    }
}
