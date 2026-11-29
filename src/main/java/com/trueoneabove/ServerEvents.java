package com.trueoneabove;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ServerEvents {
    /** Length of "Let there be light": ascension, time stop and creative mode all share it. */
    public static final int LIGHT_TICKS = 200;

    private static final Component NAME = Component.literal("§f§lTheTrueOneAbove§r");

    private static int freezeTicks = 0;
    private static final Map<UUID, Integer> creativeTimers = new HashMap<>();

    @SubscribeEvent
    public void onNameFormat(PlayerEvent.NameFormat event) {
        if (TrueOneAboveMod.isChosen(event.getEntity())) event.setDisplayname(NAME);
    }

    @SubscribeEvent
    public void onTabListName(PlayerEvent.TabListNameFormat event) {
        if (TrueOneAboveMod.isChosen(event.getEntity())) event.setDisplayName(NAME);
    }

    /** Re-applies an effect only when it is about to run out, so we don't spam update packets every tick. */
    private static void keep(ServerPlayer player, MobEffect effect, int duration, int refreshBelow, int amp) {
        MobEffectInstance current = player.getEffect(effect);
        if (current == null || current.getDuration() < refreshBelow || current.getAmplifier() < amp) {
            player.addEffect(new MobEffectInstance(effect, duration, amp, false, false));
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide) return;
        ServerPlayer player = (ServerPlayer) event.player;
        if (!TrueOneAboveMod.isChosen(player)) return;

        keep(player, MobEffects.DAMAGE_BOOST, 100, 40, 254);
        keep(player, MobEffects.DAMAGE_RESISTANCE, 100, 40, 254);
        keep(player, MobEffects.REGENERATION, 100, 40, 254);
        keep(player, MobEffects.SATURATION, 100, 40, 254);
        keep(player, MobEffects.NIGHT_VISION, 400, 240, 0);

        UUID uuid = player.getUUID();
        Integer left = creativeTimers.get(uuid);
        if (left != null) {
            if (left == 30) {
                player.serverLevel().playSound(null, player.blockPosition(),
                        SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.MASTER, 4.0F, 0.6F);
                player.serverLevel().playSound(null, player.blockPosition(),
                        SoundEvents.BEACON_POWER_SELECT, SoundSource.MASTER, 3.0F, 0.8F);
            }
            if (left <= 1) {
                creativeTimers.remove(uuid);
                player.setGameMode(GameType.SURVIVAL);
                player.fallDistance = 0.0F;
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600, 0, false, false));
                player.sendSystemMessage(Component.literal("§7§oThe light fades..."));
            } else {
                creativeTimers.put(uuid, left - 1);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerHurt(LivingAttackEvent event) {
        if (event.getEntity() instanceof Player p && TrueOneAboveMod.isChosen(p)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onChat(ServerChatEvent event) {
        String message = event.getRawText().trim();
        if (!message.equalsIgnoreCase("Let there be light")) return;

        ServerPlayer player = event.getPlayer();
        if (!TrueOneAboveMod.isChosen(player)) return;
        freezeTicks = LIGHT_TICKS;
        creativeTimers.put(player.getUUID(), LIGHT_TICKS);
        player.setGameMode(GameType.CREATIVE);
        player.fallDistance = 0.0F;

        player.serverLevel().playSound(null, player.blockPosition(),
                SoundEvents.END_PORTAL_SPAWN, SoundSource.MASTER, 2.0F, 1.5F);
        player.serverLevel().playSound(null, player.blockPosition(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.MASTER, 3.0F, 0.7F);

        TrueOneAboveMod.PACKET_HANDLER.send(PacketDistributor.ALL.noArg(),
                new Packets.Ascend(player.getUUID(), LIGHT_TICKS));

        event.setMessage(Component.literal("§f§lLet there be light."));
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) { resetState(); }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) { resetState(); }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        creativeTimers.remove(event.getEntity().getUUID());
        Reality.forget(event.getEntity().getUUID());
    }

    /** Static fields outlive a world in singleplayer, so clear them whenever a world starts or stops. */
    private static void resetState() {
        freezeTicks = 0;
        creativeTimers.clear();
        Reality.reset();
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Reality.tick();
        if (freezeTicks <= 0) return;
        freezeTicks--;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof Player || entity instanceof LivingEntity) continue;
                if (freezeTicks > 0) {
                    entity.setDeltaMovement(Vec3.ZERO);
                    entity.setNoGravity(true);
                } else {
                    entity.setNoGravity(false);
                }
            }
        }
    }

    @SubscribeEvent
    public void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (freezeTicks > 0 && !(event.getEntity() instanceof Player)) {
            event.setCanceled(true);
        }
    }
}
