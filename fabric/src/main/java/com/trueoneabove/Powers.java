package com.trueoneabove;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import com.trueoneabove.net.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Power of JayRSky: a Flarial or Atlas item gives anyone a watered-down TheTrueOneAbove for one minute
 * (a lesser reality break that leads to JayRSky, plus Strength II, Resistance II, Speed, Regeneration, Jump Boost).
 */
public final class Powers {
    public static final int DURATION = 1200;

    /** Client side only: other players known to hold authority, mapped to when it ends (ms). */
    public static final Map<UUID, Long> REMOTE = new ConcurrentHashMap<>();
    /** Server side: current holders and which item they used (-1 = unknown, e.g. after relog). */
    private static final Map<UUID, Integer> HOLDERS = new HashMap<>();

    private Powers() {}

    public static boolean hasAuthority(Player p) {
        if (ModContent.AUTHORITY.isPresent() && p.hasEffect(ModContent.AUTHORITY.get())) return true;
        if (Armor.fullSet(p)) return true;
        if (p.level().isClientSide()) {
            Long end = REMOTE.get(p.getUUID());
            return end != null && end > System.currentTimeMillis();
        }
        return false;
    }

    private static void sound(ServerPlayer p, SoundEvent e, float vol, float pitch) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), e, SoundSource.PLAYERS, vol, pitch);
    }

    public static void grant(ServerPlayer sp, int kind) {
        sp.addEffect(new MobEffectInstance(ModContent.AUTHORITY.get(), DURATION, 0, false, false, true));
        HOLDERS.put(sp.getUUID(), kind);
        sound(sp, SoundEvents.TOTEM_USE, 1.0F, kind == PowerItem.FLARIAL ? 1.25F : 0.9F);
        sound(sp, SoundEvents.BEACON_ACTIVATE, 2.0F, 1.2F);
        sound(sp, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.4F, 1.7F);
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> sp),
                new Packets.Empower(sp.getUUID(), kind, DURATION));
        if (!TrueOneAboveMod.isTheOne(sp)) {
            sp.sendSystemMessage(Component.literal("§b§oThe Power of JayRSky flows through you for one minute."));
        }
    }

    /** Called every server tick for every player. */
    public static void tick(ServerPlayer sp) {
        if (HOLDERS.isEmpty() || !HOLDERS.containsKey(sp.getUUID())) return;
        if (sp.hasEffect(ModContent.AUTHORITY.get())) return;
        HOLDERS.remove(sp.getUUID());
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> sp),
                new Packets.Empower(sp.getUUID(), -1, 0));
        if (TrueOneAboveMod.isTheOne(sp)) return;
        stripBuffs(sp);
        sound(sp, SoundEvents.BEACON_DEACTIVATE, 1.5F, 1.0F);
        sp.sendSystemMessage(Component.literal("§7§oThe Power of JayRSky fades..."));
    }

    /** Re-applies an effect only when it is about to run out (no update-packet spam). Hidden, no particles. */
    public static void keep(ServerPlayer player, net.minecraft.core.Holder<MobEffect> effect, int duration, int refreshBelow, int amp) {
        MobEffectInstance current = player.getEffect(effect);
        if (current == null || current.getDuration() < refreshBelow || current.getAmplifier() < amp) {
            player.addEffect(new MobEffectInstance(effect, duration, amp, false, false));
        }
    }

    /** Removes every hidden buff this mod applied (never potions the player drank). */
    public static void stripBuffs(ServerPlayer sp) {
        strip(sp, MobEffects.STRENGTH);
        strip(sp, MobEffects.RESISTANCE);
        strip(sp, MobEffects.REGENERATION);
        strip(sp, MobEffects.SATURATION);
        strip(sp, MobEffects.SPEED);
        strip(sp, MobEffects.JUMP_BOOST);
        MobEffectInstance nv = sp.getEffect(MobEffects.NIGHT_VISION);
        if (nv != null && !nv.isVisible()) sp.removeEffect(MobEffects.NIGHT_VISION);
    }

    private static void strip(ServerPlayer sp, net.minecraft.core.Holder<MobEffect> e) {
        MobEffectInstance i = sp.getEffect(e);
        // Only remove the hidden ones this mod applied, never a potion the player drank.
        if (i != null && !i.isVisible()) sp.removeEffect(e);
    }

    /** A holder logged back in: tell them and everyone around them. */
    public static void onLogin(ServerPlayer sp) {
        MobEffectInstance i = sp.getEffect(ModContent.AUTHORITY.get());
        if (i == null) return;
        HOLDERS.put(sp.getUUID(), -1);
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> sp),
                new Packets.Empower(sp.getUUID(), -1, i.getDuration()));
    }

    /** Someone started seeing a holder: give them the holder's state so the aura and white look show. */
    public static void onStartTracking(ServerPlayer tracker, Player target) {
        MobEffectInstance i = target.getEffect(ModContent.AUTHORITY.get());
        if (i == null) return;
        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> tracker),
                new Packets.Empower(target.getUUID(), -1, i.getDuration()));
    }

    public static void forget(UUID id) { HOLDERS.remove(id); }

    public static void reset() { HOLDERS.clear(); }
}
