package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.trueoneabove.Armor;
import com.trueoneabove.Packets;
import com.trueoneabove.Sfx;
import com.trueoneabove.TOAConfig;
import com.trueoneabove.TrueOneAboveMod;
import com.trueoneabove.ability.Abilities;
import com.trueoneabove.ability.Ability;
import com.trueoneabove.client.ClientEvents;
import com.trueoneabove.client.GateClient;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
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

    // ------------------------------------------------------------------ camera: rumble and punch

    /** Ground shaking (every tick for a while) or a single punch of shake and flash, felt less the further you are. */
    private static final class Shock {
        final double x, y, z;
        final float shake, flash, range, r, g, b;
        final int start, end;
        final boolean once;

        Shock(Vec3 at, float shake, float flash, float range, int start, int end, boolean once, float r, float g, float b) {
            this.x = at.x; this.y = at.y; this.z = at.z; this.shake = shake; this.flash = flash; this.range = range;
            this.start = start; this.end = end; this.once = once; this.r = r; this.g = g; this.b = b;
        }
    }

    private static final List<Shock> SHOCKS = new ArrayList<>();

    /** The ground trembles for dur ticks (after delay), power ~0.3 (a hum) to ~1.2 (the world ending). */
    public static void rumble(Vec3 at, float power, float range, int delay, int dur) {
        if (SHOCKS.size() < 64) SHOCKS.add(new Shock(at, power, 0f, range, tick + delay, tick + delay + dur, false, 1f, 1f, 1f));
        if (power >= 0.5f) accent(at, 0f, 1f, 1f, 1f, delay, Sfx.RUMBLE.get(), 0.5f + 0.3f * power, 0.9f);
    }

    /** One blow (after delay): shake up to ~2.5, a flash of that strength, both fading with distance. */
    public static void punch(Vec3 at, float shake, float flash, float range, int delay, float r, float g, float b) {
        if (SHOCKS.size() < 64) SHOCKS.add(new Shock(at, shake, flash, range, tick + delay, tick + delay + 1, true, r, g, b));
        if (shake >= 0.2f) {
            // the blow itself: a shock ring, a lens flare, streaks and a layered hit that arrives a moment after the light
            boolean arcane = b >= r;
            SoundEvent ev = shake >= 2f ? Sfx.HIT_HUGE.get()
                    : shake >= 0.9f ? (arcane ? Sfx.HIT_ARCANE_L.get() : Sfx.HIT_HEAVY_L.get())
                    : (arcane ? Sfx.HIT_ARCANE_S.get() : Sfx.HIT_HEAVY_S.get());
            accent(at, 2.5f + shake * 7f, r, g, b, delay, ev, Math.min(3.5f, 0.8f + shake * 1.2f), 0.95f + 0.1f * (float) Math.random());
        }
    }

    // ------------------------------------------------------------------ accents: the premium touch on every blow

    private static final class Accent {
        final double x, y, z;
        final float size, r, g, b;
        final int start;

        Accent(Vec3 at, float size, float r, float g, float b, int start) {
            this.x = at.x; this.y = at.y; this.z = at.z; this.size = size; this.r = r; this.g = g; this.b = b; this.start = start;
        }
    }

    private static final List<Accent> ACCENTS = new ArrayList<>();
    private static final int ACCENT_LIFE = 26;

    /**
     * A blow at a point, size blocks across (0 = sound only): after delay ticks plays the hit sound there (late by distance, like
     * thunder) and draws a shock ring, flare and streaks for about a second.
     */
    public static void accent(Vec3 at, float size, float r, float g, float b, int delay, SoundEvent ev, float vol, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (size > 0f && ACCENTS.size() < 24) ACCENTS.add(new Accent(at, size, r, g, b, tick + delay));
        if (ev != null) {
            if (delay <= 0) mc.level.playLocalSound(at.x, at.y, at.z, ev, SoundSource.PLAYERS, vol, pitch, true);
            else DELAYED.add(new Object[] {tick + delay, at, ev, vol, pitch});
        }
    }

    private static final List<Object[]> DELAYED = new ArrayList<>();

    private static void accents(Minecraft mc) {
        if (!DELAYED.isEmpty() && mc.level != null) {
            java.util.Iterator<Object[]> it = DELAYED.iterator();
            while (it.hasNext()) {
                Object[] d = it.next();
                if (tick < (Integer) d[0]) continue;
                it.remove();
                Vec3 at = (Vec3) d[1];
                mc.level.playLocalSound(at.x, at.y, at.z, (SoundEvent) d[2], SoundSource.PLAYERS, (Float) d[3], (Float) d[4], true);
            }
        }
        ACCENTS.removeIf(a -> tick - a.start > ACCENT_LIFE);
    }

    private static void renderAccents(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        if (ACCENTS.isEmpty()) return;
        Draw.axes(cam);
        Vec3 cp = cam.getPosition();
        org.joml.Matrix4f m = ps.last().pose();
        com.mojang.blaze3d.vertex.VertexConsumer add = buf.getBuffer(com.trueoneabove.client.FxRenderTypes.GATE_ADD);
        float now = tick + pt;
        for (Accent a : ACCENTS) {
            float age = now - a.start;
            if (age < 0f || age > ACCENT_LIFE) continue;
            float u = age / ACCENT_LIFE, e = 1f - (1f - u) * (1f - u) * (1f - u), fade = 1f - u;
            float x = (float) (a.x - cp.x), y = (float) (a.y - cp.y), z = (float) (a.z - cp.z), s = a.size;
            float hot = 1f - Mth.clamp(age / 5f, 0f, 1f);
            Draw.flare(add, m, x, y, z, s * (0.5f + 0.9f * hot), 1f, 1f, 1f, 0.9f * hot);
            Draw.glow(add, m, x, y, z, s * (0.8f + 1.4f * e), a.r, a.g, a.b, 0.5f * fade * fade);
            Draw.ring(add, m, x, y, z, 0f, 1f, 0f, s * (0.3f + 1.7f * e), 0f, a.r, a.g, a.b, 0.8f * fade);
            Draw.ring(add, m, x, y, z, Draw.lx, Draw.ly, Draw.lz, s * (0.2f + 1.3f * e), 0f, 1f, 1f, 1f, 0.5f * fade);
            Draw.streaks(add, m, x, y, z, 14, s * 1.6f, u, s * 0.05f + 0.05f, false, (long) (a.x * 31 + a.z * 17 + a.start), a.r, a.g, a.b, 0.9f);
        }
    }

    private static void shocks(Minecraft mc) {
        if (SHOCKS.isEmpty()) return;
        if (mc.player == null) { SHOCKS.clear(); return; }
        Vec3 me = mc.player.position();
        java.util.Iterator<Shock> it = SHOCKS.iterator();
        while (it.hasNext()) {
            Shock s = it.next();
            if (tick >= s.end) { it.remove(); continue; }
            if (tick < s.start) continue;
            double dx = me.x - s.x, dy = me.y - s.y, dz = me.z - s.z;
            float f = 1f - Mth.clamp((float) Math.sqrt(dx * dx + dy * dy + dz * dz) / s.range, 0f, 1f);
            f *= f;
            if (f < 0.01f) continue;
            if (s.once) {
                com.trueoneabove.client.ClientState.addShake(s.shake * f);
                if (s.shake >= 1.4f && f > 0.45f) com.trueoneabove.client.ClientState.impactStart = com.trueoneabove.client.ClientState.tick;
                if (s.flash > 0f) com.trueoneabove.client.ClientState.flash(Math.min(1f, s.flash * f * 1.4f), s.r, s.g, s.b);
            } else {
                // the shake decays 12% a tick, so this holds it near power * 0.6
                float fade = Math.min(1f, (s.end - tick) / 20f) * Math.min(1f, (tick - s.start + 1) / 10f);
                com.trueoneabove.client.ClientState.addShake(s.shake * f * 0.075f * fade);
            }
        }
    }

    public static void tick(Minecraft mc) {
        tick++;
        shocks(mc);
        accents(mc);
        for (Part p : PARTS.values()) if (p.active()) p.tick(mc);
    }

    public static boolean active() {
        if (!ACCENTS.isEmpty() || !DELAYED.isEmpty()) return true;
        for (Part p : PARTS.values()) if (p.active()) return true;
        return false;
    }

    public static void render(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        for (Part p : PARTS.values()) if (p.active()) p.render(ps, buf, cam, pt);
        renderAccents(ps, buf, cam, pt);
    }

    /** After the effects are flushed: real blocks in flight (flushed here if any were drawn). */
    public static void renderBlocks(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {
        boolean any = false;
        for (Part p : PARTS.values()) if (p.active()) any |= p.renderBlocks(ps, buf, cam, pt);
        if (any) buf.endBatch();
    }

    public static void clear() {
        SHOCKS.clear();
        ACCENTS.clear();
        DELAYED.clear();
        sent = null;
        waitUp = false;
        for (Part p : PARTS.values()) p.clear();
    }
}
