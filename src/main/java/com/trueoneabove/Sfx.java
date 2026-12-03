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

    /**
     * The effects are recorded at the pitch they should be heard at; the old calls were tuned for vanilla sounds
     * (0.4 to 2.0), so squeeze that range into a gentle +-15% around the original.
     */
    public static float p(float pitch) {
        float u = Math.max(0.0F, Math.min(1.0F, (pitch - 0.4F) / 1.6F));
        return 0.85F + 0.25F * u;
    }
}
