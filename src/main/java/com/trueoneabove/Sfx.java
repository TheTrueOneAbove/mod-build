package com.trueoneabove;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * Sound effects of the Alt abilities. Every file under sounds/fx is synthesised from scratch by tools/gen_sfx.py
 * (nothing sampled or taken from another mod); the events are declared in sounds.json.
 */
public final class Sfx {
    private Sfx() {}

    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, TrueOneAboveMod.MODID);

    private static RegistryObject<SoundEvent> raw(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(TrueOneAboveMod.MODID, name)));
    }

    private static RegistryObject<SoundEvent> reg(String name) {
        return SOUNDS.register("fx." + name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(TrueOneAboveMod.MODID, "fx." + name)));
    }

    public static final RegistryObject<SoundEvent> BOOM = reg("boom");
    public static final RegistryObject<SoundEvent> BOOM_HUGE = reg("boom_huge");
    public static final RegistryObject<SoundEvent> CRACK = reg("crack");
    public static final RegistryObject<SoundEvent> THUNDER = reg("thunder");
    public static final RegistryObject<SoundEvent> SURGE = reg("surge");
    public static final RegistryObject<SoundEvent> POWER_UP = reg("power_up");
    public static final RegistryObject<SoundEvent> POWER_DOWN = reg("power_down");
    public static final RegistryObject<SoundEvent> HUM = reg("hum");
    public static final RegistryObject<SoundEvent> PULSE = reg("pulse");
    public static final RegistryObject<SoundEvent> HEARTBEAT = reg("heartbeat");
    public static final RegistryObject<SoundEvent> CHIME = reg("chime");
    public static final RegistryObject<SoundEvent> TOLL = reg("toll");
    public static final RegistryObject<SoundEvent> SLAM = reg("slam");
    public static final RegistryObject<SoundEvent> GRIND = reg("grind");
    public static final RegistryObject<SoundEvent> ZAP = reg("zap");
    public static final RegistryObject<SoundEvent> IGNITE = reg("ignite");
    public static final RegistryObject<SoundEvent> FIREBALL = reg("fireball");
    public static final RegistryObject<SoundEvent> FLAME = reg("flame");
    public static final RegistryObject<SoundEvent> SONIC_CHARGE = reg("sonic_charge");
    public static final RegistryObject<SoundEvent> AWAKEN = reg("awaken");
    public static final RegistryObject<SoundEvent> RIFT = reg("rift");
    public static final RegistryObject<SoundEvent> WHOOSH = reg("whoosh");
    public static final RegistryObject<SoundEvent> ROCK = reg("rock");
    public static final RegistryObject<SoundEvent> BEAM = reg("beam");
    public static final RegistryObject<SoundEvent> IMPLOSION = reg("implosion");
    public static final RegistryObject<SoundEvent> TICK = reg("tick");

    // the premium layers (tools/gen_premium_sfx.py): I am Atomic's katana, riser, flurry and blast, and the swell / impact / shimmer under every ability
    public static final RegistryObject<SoundEvent> ATOMIC_DRAW = reg("atomic_draw");
    public static final RegistryObject<SoundEvent> ATOMIC_SLASH = reg("atomic_slash");
    public static final RegistryObject<SoundEvent> ATOMIC_FLURRY = reg("atomic_flurry");
    public static final RegistryObject<SoundEvent> ATOMIC_RISER = reg("atomic_riser");
    public static final RegistryObject<SoundEvent> ATOMIC_BLAST = reg("atomic_blast");
    public static final RegistryObject<SoundEvent> SWELL = reg("swell");
    public static final RegistryObject<SoundEvent> IMPACT = reg("impact");
    public static final RegistryObject<SoundEvent> SHIMMER = reg("shimmer");
    public static final RegistryObject<SoundEvent> HIT_ARCANE_S = reg("hit_arcane_s");
    public static final RegistryObject<SoundEvent> HIT_ARCANE_L = reg("hit_arcane_l");
    public static final RegistryObject<SoundEvent> HIT_HEAVY_S = reg("hit_heavy_s");
    public static final RegistryObject<SoundEvent> HIT_HEAVY_L = reg("hit_heavy_l");
    public static final RegistryObject<SoundEvent> HIT_HUGE = reg("hit_huge");
    public static final RegistryObject<SoundEvent> RUMBLE = reg("rumble");

    // God Wand's own sound sequences (mono copies), see THIRD_PARTY_NOTICES.md
    public static final RegistryObject<SoundEvent> GW_ATOMIC_BLAST = raw("gw.atomic_blast");
    public static final RegistryObject<SoundEvent> GW_ATOMIC_CHARGE = raw("gw.atomic_charge");
    public static final RegistryObject<SoundEvent> GW_BLUE_APPEAR = raw("gw.blue_appear");
    public static final RegistryObject<SoundEvent> GW_BLUE_HOLD = raw("gw.blue_hold");
    public static final RegistryObject<SoundEvent> GW_BLUE_READY = raw("gw.blue_ready");
    public static final RegistryObject<SoundEvent> GW_BLUE_VANISH = raw("gw.blue_vanish");
    public static final RegistryObject<SoundEvent> GW_DOMINION_FIRE = raw("gw.dominion_fire");
    public static final RegistryObject<SoundEvent> GW_DOMINION_IMPACT = raw("gw.dominion_impact");
    public static final RegistryObject<SoundEvent> GW_DOMINION_ORBIT_LOOP = raw("gw.dominion_orbit_loop");
    public static final RegistryObject<SoundEvent> GW_DOMINION_PICKUP = raw("gw.dominion_pickup");
    public static final RegistryObject<SoundEvent> GW_DOMINION_VOLLEY_CHARGE = raw("gw.dominion_volley_charge");
    public static final RegistryObject<SoundEvent> GW_DOMINION_VOLLEY_RELEASE = raw("gw.dominion_volley_release");
    public static final RegistryObject<SoundEvent> GW_EARTH_DRILL_SEQUENCE = raw("gw.earth_drill_sequence");
    public static final RegistryObject<SoundEvent> GW_FUGA_CHARGE = raw("gw.fuga_charge");
    public static final RegistryObject<SoundEvent> GW_FUGA_END = raw("gw.fuga_end");
    public static final RegistryObject<SoundEvent> GW_FUGA_HOLD = raw("gw.fuga_hold");
    public static final RegistryObject<SoundEvent> GW_FUGA_RELEASE = raw("gw.fuga_release");
    public static final RegistryObject<SoundEvent> GW_GATE_BUILD = raw("gw.gate_build");
    public static final RegistryObject<SoundEvent> GW_GATE_COMMAND = raw("gw.gate_command");
    public static final RegistryObject<SoundEvent> GW_GATE_END = raw("gw.gate_end");
    public static final RegistryObject<SoundEvent> GW_GATE_KILL = raw("gw.gate_kill");
    public static final RegistryObject<SoundEvent> GW_GATE_RAIN = raw("gw.gate_rain");
    public static final RegistryObject<SoundEvent> GW_GATE_STRIKE = raw("gw.gate_strike");
    public static final RegistryObject<SoundEvent> GW_GATE_STRIKE_FAR = raw("gw.gate_strike_far");
    public static final RegistryObject<SoundEvent> GW_PURPLE_FIRE = raw("gw.purple_fire");
    public static final RegistryObject<SoundEvent> GW_PURPLE_FORMATION = raw("gw.purple_formation");
    public static final RegistryObject<SoundEvent> GW_PURPLE_LOOP = raw("gw.purple_loop");
    public static final RegistryObject<SoundEvent> GW_PURPLE_MAX = raw("gw.purple_max");
    public static final RegistryObject<SoundEvent> GW_PURPLE_SMALL = raw("gw.purple_small");
    public static final RegistryObject<SoundEvent> GW_RED_FIRE = raw("gw.red_fire");
    public static final RegistryObject<SoundEvent> GW_RED_FORMATION = raw("gw.red_formation");
    public static final RegistryObject<SoundEvent> GW_RED_HOLDING = raw("gw.red_holding");
    public static final RegistryObject<SoundEvent> GW_SUPERNOVA_SEQUENCE = raw("gw.supernova_sequence");

    /** Stops a sound event for everyone near (a charge that was cancelled while its long sound was still playing). */
    public static void stop(net.minecraft.server.level.ServerLevel level, net.minecraft.world.phys.Vec3 at, double r, RegistryObject<SoundEvent> ev) {
        level.getServer().getPlayerList().broadcast(null, at.x, at.y, at.z, r, level.dimension(),
                new net.minecraft.network.protocol.game.ClientboundStopSoundPacket(ev.getId(), net.minecraft.sounds.SoundSource.PLAYERS));
    }

    /**
     * The effects are recorded at the pitch they should be heard at; the old calls were tuned for vanilla sounds
     * (0.4 to 2.0), so squeeze that range into a gentle +-15% around the original.
     */
    public static float p(float pitch) {
        float u = Math.max(0.0F, Math.min(1.0F, (pitch - 0.4F) / 1.6F));
        return 0.85F + 0.25F * u;
    }
}
