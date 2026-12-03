package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.trueoneabove.Armor;
import com.trueoneabove.Packets;
import com.trueoneabove.TOAConfig;
import com.trueoneabove.TrueOneAboveMod;
import com.trueoneabove.ability.Abilities;
import com.trueoneabove.ability.Ability;
import com.trueoneabove.client.ClientEvents;
import com.trueoneabove.client.GateClient;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;

import java.util.EnumMap;
import java.util.Map;

/** The Alt bind for the abilities other than the Gate, and every ability's effects on this client. */
public final class AbilityClient {
    private AbilityClient() {}

    private static final Map<Ability, Part> PARTS = new EnumMap<>(Ability.class);

    /** Client ticks since the game started (the abilities' clock). */
    public static int tick;

    static {
        PARTS.put(Ability.SPATIAL_PATH, new SpatialPathClient());
        PARTS.put(Ability.STONE_CANNON, new StoneCannonClient());
        PARTS.put(Ability.SINGULARITY, new SingularityClient());
        PARTS.put(Ability.EARTH_DRILL, new EarthDrillClient());
        PARTS.put(Ability.SUPERNOVA, new SupernovaClient());
        PARTS.put(Ability.ATOMIC, new AtomicClient());
        PARTS.put(Ability.FUGA, new FugaClient());
        PARTS.put(Ability.SILENT_GATE, new SilentGateClient());
        PARTS.put(Ability.PURPLE, new PurpleClient());
        PARTS.put(Ability.BLOCK_DOMINION, new BlockDominionClient());
    }

    public static Part part(Ability a) { return PARTS.get(a); }

    /** The ability chosen in the menu (the Gate if the config isn't loaded or names one not built yet). */
    public static Ability selected() {
        try {
            Ability a = TOAConfig.ALT_ABILITY.get();
            return a != null && a.ready ? a : Ability.GATE;
        } catch (RuntimeException e) {
            return Ability.GATE;
        }
    }

    // ------------------------------------------------------------------ Alt

    /** The ability Alt-down was sent for (null = none held). */
    private static Ability sent;
    /** Alt went down when it couldn't cast: wait for it to come up before trying again. */
    private static boolean waitUp;

    /** Every client tick: Alt down / up for the chosen ability (the Gate keeps its own handling in GateClient). */
    public static void input(Minecraft mc) {
        Ability sel = selected();
        boolean down = mc.player != null && mc.screen == null && mc.isWindowActive() && ClientEvents.GATE_KEY.isDown();
        if (sent != null) {
            if (!down || sel != sent) {
                send(sent, Abilities.RELEASE);
                sent = null;
                waitUp = down;
            }
            return;
        }
        if (!down) {
            waitUp = false;
            return;
        }
        if (waitUp) return;
        if (sel == Ability.GATE || GateClient.localActive() || Armor.atlasPieces(mc.player) <= 0) {
            waitUp = true;
            return;
        }
        send(sel, Abilities.PRESS);
        sent = sel;
    }

    /** Alt is down for this ability right now. */
    public static boolean holding(Ability a) { return sent == a; }

    private static void send(Ability a, int action) {
        TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.AbilityInput(a.ordinal(), action));
    }

    // ------------------------------------------------------------------ effects

    public static void onFx(Packets.AbilityFx m) {
        Part p = PARTS.get(Ability.byId(m.ability));
        if (p != null) p.fx(m);
    }

    public static void tick(Minecraft mc) {
        tick++;
        for (Part p : PARTS.values()) if (p.active()) p.tick(mc);
    }

    public static boolean active() {
        for (Part p : PARTS.values()) if (p.active()) return true;
        return false;
    }

    public static void render(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        for (Part p : PARTS.values()) if (p.active()) p.render(ps, buf, cam, pt);
    }

    /** After the effects are flushed: real blocks in flight (flushed here if any were drawn). */
    public static void renderBlocks(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        boolean any = false;
        for (Part p : PARTS.values()) if (p.active()) any |= p.renderBlocks(ps, buf, cam, pt);
        if (any) buf.endBatch();
    }

    public static void clear() {
        sent = null;
        waitUp = false;
        for (Part p : PARTS.values()) p.clear();
    }
}
