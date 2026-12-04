package com.trueoneabove;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

public final class Packets {
    private Packets() {}

    /** Every message: a Fabric payload, written and read by the same code as before. */
    public interface Msg extends CustomPacketPayload {
        @Override default Type<? extends CustomPacketPayload> type() { return Packets.type(getClass()); }
    }

    private static final java.util.Map<Class<?>, CustomPacketPayload.Type<?>> TYPES = new java.util.HashMap<>();

    @SuppressWarnings("unchecked")
    public static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(Class<T> c) { return (CustomPacketPayload.Type<T>) TYPES.get(c); }

    private static <T extends Msg> void reg(String name, Class<T> c, java.util.function.BiConsumer<FriendlyByteBuf, T> enc,
                                            java.util.function.Function<FriendlyByteBuf, T> dec, boolean toServer) {
        CustomPacketPayload.Type<T> t = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, name));
        TYPES.put(c, t);
        StreamCodec<RegistryFriendlyByteBuf, T> codec = StreamCodec.of(enc::accept, dec::apply);
        if (toServer) PayloadTypeRegistry.serverboundPlay().register(t, codec);
        else PayloadTypeRegistry.clientboundPlay().registerLarge(t, codec, 8 * 1024 * 1024);
    }

    public static void register() {
        reg("realitypunch", RealityPunch.class, (b, m) -> RealityPunch.encode(m, b), RealityPunch::decode, true);
        ServerPlayNetworking.registerGlobalReceiver(type(RealityPunch.class), (m, ctx) -> RealityPunch.handle(m, ctx.player()));
        reg("ascend", Ascend.class, (b, m) -> Ascend.encode(m, b), Ascend::decode, false);
        reg("realitybreak", RealityBreak.class, (b, m) -> RealityBreak.encode(m, b), RealityBreak::decode, false);
        reg("setdestination", SetDestination.class, (b, m) -> SetDestination.encode(m, b), SetDestination::decode, true);
        ServerPlayNetworking.registerGlobalReceiver(type(SetDestination.class), (m, ctx) -> SetDestination.handle(m, ctx.player()));
        reg("domaincast", DomainCast.class, (b, m) -> DomainCast.encode(m, b), DomainCast::decode, true);
        ServerPlayNetworking.registerGlobalReceiver(type(DomainCast.class), (m, ctx) -> DomainCast.handle(m, ctx.player()));
        reg("domainstart", DomainStart.class, (b, m) -> DomainStart.encode(m, b), DomainStart::decode, false);
        reg("spaghetti", Spaghetti.class, (b, m) -> Spaghetti.encode(m, b), Spaghetti::decode, false);
        reg("willcast", WillCast.class, (b, m) -> {}, b -> new WillCast(), true);
        ServerPlayNetworking.registerGlobalReceiver(type(WillCast.class), (m, ctx) -> WillCast.handle(m, ctx.player()));
        reg("willmenu", WillMenu.class, (b, m) -> WillMenu.encode(m, b), WillMenu::decode, false);
        reg("willbring", WillBring.class, (b, m) -> WillBring.encode(m, b), WillBring::decode, true);
        ServerPlayNetworking.registerGlobalReceiver(type(WillBring.class), (m, ctx) -> WillBring.handle(m, ctx.player()));
        reg("willclose", WillClose.class, (b, m) -> {}, b -> new WillClose(), true);
        ServerPlayNetworking.registerGlobalReceiver(type(WillClose.class), (m, ctx) -> WillClose.handle(m, ctx.player()));
        reg("whitehole", WhiteHole.class, (b, m) -> WhiteHole.encode(m, b), WhiteHole::decode, false);
        reg("willchunk", WillChunk.class, (b, m) -> WillChunk.encode(m, b), WillChunk::decode, false);
        reg("cut", Cut.class, (b, m) -> Cut.encode(m, b), Cut::decode, false);
        reg("gatecast", GateCast.class, (b, m) -> {}, b -> new GateCast(), true);
        ServerPlayNetworking.registerGlobalReceiver(type(GateCast.class), (m, ctx) -> GateCast.handle(m, ctx.player()));
        reg("gatestart", GateStart.class, (b, m) -> GateStart.encode(m, b), GateStart::decode, false);
        reg("gatetarget", GateTarget.class, (b, m) -> GateTarget.encode(m, b), GateTarget::decode, false);
        reg("gatefinale", GateFinale.class, (b, m) -> GateFinale.encode(m, b), GateFinale::decode, false);
        reg("gatecommand", GateCommand.class, (b, m) -> {}, b -> new GateCommand(), true);
        ServerPlayNetworking.registerGlobalReceiver(type(GateCommand.class), (m, ctx) -> GateCommand.handle(m, ctx.player()));
        reg("gatego", GateGo.class, (b, m) -> b.writeUUID(m.caster), b -> new GateGo(b.readUUID()), false);
        reg("gatevictims", GateVictims.class, (b, m) -> GateVictims.encode(m, b), GateVictims::decode, false);
        reg("gateend", GateEnd.class, (b, m) -> b.writeUUID(m.caster), b -> new GateEnd(b.readUUID()), false);
        reg("belowsync", BelowSync.class, (b, m) -> BelowSync.encode(m, b), BelowSync::decode, false);
        reg("debris", Debris.class, (b, m) -> Debris.encode(m, b), Debris::decode, false);
        reg("cutrequest", CutRequest.class, (b, m) -> {}, b -> new CutRequest(), true);
        ServerPlayNetworking.registerGlobalReceiver(type(CutRequest.class), (m, ctx) -> CutRequest.handle(m, ctx.player()));
        reg("empower", Empower.class, (b, m) -> Empower.encode(m, b), Empower::decode, false);
        reg("abilityinput", AbilityInput.class, (b, m) -> AbilityInput.encode(m, b), AbilityInput::decode, true);
        ServerPlayNetworking.registerGlobalReceiver(type(AbilityInput.class), (m, ctx) -> AbilityInput.handle(m, ctx.player()));
        reg("abilityfx", AbilityFx.class, (b, m) -> AbilityFx.encode(m, b), AbilityFx::decode, false);
    }

    // ------------------------------------------------------------ the other abilities (com.trueoneabove.ability)

    /** Client -> server: Alt went down (action 0) or up (1) with this ability chosen in the menu. */
    public static class AbilityInput implements Msg {
        public final int ability, action;

        public AbilityInput(int ability, int action) { this.ability = ability; this.action = action; }

        public static void encode(AbilityInput m, FriendlyByteBuf b) { b.writeVarInt(m.ability); b.writeVarInt(m.action); }

        public static AbilityInput decode(FriendlyByteBuf b) { return new AbilityInput(b.readVarInt(), b.readVarInt()); }

        public static void handle(AbilityInput m, ServerPlayer sender) {
            
                ServerPlayer p = sender;
                if (p != null) com.trueoneabove.ability.Abilities.input(p, m.ability, m.action);
            
        }
    }

    /**
     * Server -> clients: something for an ability to draw. What the numbers mean is up to each ability and kind
     * (see the ability's client class); entity is usually the caster's id.
     */
    public static class AbilityFx implements Msg {
        public final int ability, kind, entity;
        public final double x, y, z;
        public final float[] f;
        public final int[] n;
        public final long[] l;

        public AbilityFx(int ability, int kind, int entity, double x, double y, double z, float[] f, int[] n, long[] l) {
            this.ability = ability; this.kind = kind; this.entity = entity;
            this.x = x; this.y = y; this.z = z;
            this.f = f == null ? new float[0] : f;
            this.n = n == null ? new int[0] : n;
            this.l = l == null ? new long[0] : l;
        }

        public AbilityFx(com.trueoneabove.ability.Ability a, int kind, int entity, net.minecraft.world.phys.Vec3 at, float... f) {
            this(a.ordinal(), kind, entity, at.x, at.y, at.z, f, null, null);
        }

        public static void encode(AbilityFx m, FriendlyByteBuf b) {
            b.writeVarInt(m.ability); b.writeVarInt(m.kind); b.writeVarInt(m.entity);
            b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z);
            b.writeVarInt(m.f.length);
            for (float v : m.f) b.writeFloat(v);
            b.writeVarInt(m.n.length);
            for (int v : m.n) b.writeVarInt(v);
            b.writeVarInt(m.l.length);
            for (long v : m.l) b.writeLong(v);
        }

        public static AbilityFx decode(FriendlyByteBuf b) {
            int ab = b.readVarInt(), kind = b.readVarInt(), ent = b.readVarInt();
            double x = b.readDouble(), y = b.readDouble(), z = b.readDouble();
            int nf = b.readVarInt();
            if (nf < 0 || nf > 1024) throw new IllegalArgumentException("AbilityFx: " + nf + " floats");
            float[] f = new float[nf];
            for (int i = 0; i < nf; i++) f[i] = b.readFloat();
            int nn = b.readVarInt();
            if (nn < 0 || nn > 8192) throw new IllegalArgumentException("AbilityFx: " + nn + " ints");
            int[] n = new int[nn];
            for (int i = 0; i < nn; i++) n[i] = b.readVarInt();
            int nl = b.readVarInt();
            if (nl < 0 || nl > 8192) throw new IllegalArgumentException("AbilityFx: " + nl + " longs");
            long[] l = new long[nl];
            for (int i = 0; i < nl; i++) l[i] = b.readLong();
            return new AbilityFx(ab, kind, ent, x, y, z, f, n, l);
        }

    }

    // ------------------------------------------------------------ the Gate of Babylon

    /** Client -> server: Alt three times in Atlas armor. */
    public static class GateCast implements Msg {
        public static void handle(GateCast m, ServerPlayer sender) {
             ServerPlayer p = sender; if (p != null) Gate.cast(p); 
        }
    }

    /** Client -> server: the caster right-clicked (or pressed Alt) while their Gate waits: unleash the swords. */
    public static class GateCommand implements Msg {
        public static void handle(GateCommand m, ServerPlayer sender) {
             ServerPlayer p = sender; if (p != null) Gate.command(p); 
        }
    }

    /** Server -> clients: a waiting Gate was unleashed (the story clock runs again). */
    public static class GateGo implements Msg {
        public final UUID caster;

        public GateGo(UUID caster) { this.caster = caster; }

    }

    /** Server -> clients: a Gate opened. Everything the clients draw follows from this, the target and the clock. */
    public static class GateStart implements Msg {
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

    }

    /** Server -> clients: who the Gate is firing at now (entity id, -1 for none) and where. */
    public static class GateTarget implements Msg {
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

    }

    /** Server -> clients: who else the rain of small swords is hitting (entity ids; never the opponent). */
    public static class GateVictims implements Msg {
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

    }

    /** Server -> clients: where the last sword will strike, and the crater it leaves there (radius 0: none). */
    public static class GateFinale implements Msg {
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

    }

    /** Server -> clients: the Gate closed (time's up, or the caster died or left). */
    public static class GateEnd implements Msg {
        public final UUID caster;

        public GateEnd(UUID caster) { this.caster = caster; }

    }

    // ------------------------------------------------------------ /below

    /** Server -> client: who TheTrueOneAbove has granted their power to. */
    public static class BelowSync implements Msg {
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

    }

    // ------------------------------------------------------------ black hole debris

    /**
     * Server -> clients: these blocks were just torn out of the ground by a black hole at (x, y, z). Clients
     * animate them flying in; no entities exist on the server, so this costs one small packet per tick.
     */
    public static class Debris implements Msg {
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

    }

    // ------------------------------------------------------------ cutting the universe

    /** Client -> server: Right Shift with a Flarial / Atlas sword in hand. */
    public static class CutRequest implements Msg {
        public static void handle(CutRequest m, ServerPlayer sender) {
             ServerPlayer p = sender; if (p != null) UniverseCut.request(p); 
        }
    }

    /** Server -> clients: the universe was cut along this plane (origin, forward, slash axis). kind 2 = TheTrueOneAbove. */
    public static class Cut implements Msg {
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

    }

    // ------------------------------------------------------------ The Will of JayRSky

    /** Client -> server: Jump + Right Shift. */
    public static class WillCast implements Msg {
        public static void handle(WillCast m, ServerPlayer sender) {
             ServerPlayer p = sender; if (p != null) Will.cast(p); 
        }
    }

    /** Client -> server: the Will menu was closed without choosing. */
    public static class WillClose implements Msg {
        public static void handle(WillClose m, ServerPlayer sender) {
             ServerPlayer p = sender; if (p != null) Will.close(p); 
        }
    }

    /** Server -> caster: open the Will menu with these dimensions. */
    public static class WillMenu implements Msg {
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

    }

    /** Client -> server: bring this dimension's land here. */
    public static class WillBring implements Msg {
        public final String dim;
        public final int radius;
        public final boolean spawn;

        public WillBring(String dim, int radius, boolean spawn) { this.dim = dim; this.radius = radius; this.spawn = spawn; }

        public static void encode(WillBring m, FriendlyByteBuf b) { b.writeUtf(m.dim, 256); b.writeVarInt(m.radius); b.writeBoolean(m.spawn); }

        public static WillBring decode(FriendlyByteBuf b) { return new WillBring(b.readUtf(256), b.readVarInt(), b.readBoolean()); }

        public static void handle(WillBring m, ServerPlayer sender) {
            
                ServerPlayer p = sender;
                if (p != null) Will.bring(p, m.dim, m.radius, m.spawn);
            
        }
    }

    /** Server -> clients: a white hole opened (active) or closed. */
    public static class WhiteHole implements Msg {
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

    }

    /** Server -> clients: chunk is about to be reshaped (0) or has been (1). */
    public static class WillChunk implements Msg {
        public final int cx, cz, state;

        public WillChunk(int cx, int cz, int state) { this.cx = cx; this.cz = cz; this.state = state; }

        public static void encode(WillChunk m, FriendlyByteBuf b) { b.writeInt(m.cx); b.writeInt(m.cz); b.writeByte(m.state); }

        public static WillChunk decode(FriendlyByteBuf b) { return new WillChunk(b.readInt(), b.readInt(), b.readByte()); }

    }

    /** Server -> clients: this entity is being spaghettified into the rift at x/y/z. */
    public static class Spaghetti implements Msg {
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

    }

    /** Server -> clients: this player gained (ticks > 0) or lost (ticks = 0) borrowed authority. kind -1 = no burst. */
    public static class Empower implements Msg {
        public final UUID id;
        public final int kind, ticks;

        public Empower(UUID id, int kind, int ticks) { this.id = id; this.kind = kind; this.ticks = ticks; }

        public static void encode(Empower m, FriendlyByteBuf b) { b.writeUUID(m.id); b.writeVarInt(m.kind + 1); b.writeVarInt(m.ticks); }

        public static Empower decode(FriendlyByteBuf b) { return new Empower(b.readUUID(), b.readVarInt() - 1, b.readVarInt()); }

    }

    /** Client -> server: Crouch + Right Shift. */
    public static class DomainCast implements Msg {
        public static void encode(DomainCast m, FriendlyByteBuf b) {}

        public static DomainCast decode(FriendlyByteBuf b) { return new DomainCast(); }

        public static void handle(DomainCast m, ServerPlayer sender) {
            
                ServerPlayer p = sender;
                if (p != null) Domain.start(p);
            
        }
    }

    /** Server -> clients: a domain opened here. */
    public static class DomainStart implements Msg {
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

    }

    /** Client -> server: which dimension the chosen player's rifts lead to ("" = automatic). */
    public static class SetDestination implements Msg {
        public final String dim;

        public SetDestination(String dim) { this.dim = dim == null ? "" : dim; }

        public static void encode(SetDestination m, FriendlyByteBuf b) { b.writeUtf(m.dim, 128); }

        public static SetDestination decode(FriendlyByteBuf b) { return new SetDestination(b.readUtf(128)); }

        public static void handle(SetDestination m, ServerPlayer sender) {
            final String dim = m.dim;
            
                ServerPlayer p = sender;
                if (p != null && TrueOneAboveMod.isChosen(p)) Wonderland.choose(p.getUUID(), dim);
            
        }
    }

    /** Client -> server: Right Shift pressed. */
    public static class RealityPunch implements Msg {
        public static void encode(RealityPunch m, FriendlyByteBuf b) {}

        public static RealityPunch decode(FriendlyByteBuf b) { return new RealityPunch(); }

        public static void handle(RealityPunch m, ServerPlayer sender) {
            
                ServerPlayer p = sender;
                if (p != null) Reality.punch(p);
            
        }
    }

    /** Server -> clients: this player is ascending. */
    public static class Ascend implements Msg {
        public final UUID id;
        public final int duration;

        public Ascend(UUID id, int duration) { this.id = id; this.duration = duration; }

        public static void encode(Ascend m, FriendlyByteBuf b) { b.writeUUID(m.id); b.writeVarInt(m.duration); }

        public static Ascend decode(FriendlyByteBuf b) { return new Ascend(b.readUUID(), b.readVarInt()); }

    }

    /** Server -> clients: reality tore open at this position. */
    public static class RealityBreak implements Msg {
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

    }
}
