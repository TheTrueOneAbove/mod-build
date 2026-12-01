package com.trueoneabove;

import net.minecraft.network.chat.Component;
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
import com.mojang.brigadier.Command;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.RegisterCommandsEvent;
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
        if (TrueOneAboveMod.isTheOne(event.getEntity())) event.setDisplayname(NAME);
    }

    @SubscribeEvent
    public void onTabListName(PlayerEvent.TabListNameFormat event) {
        if (TrueOneAboveMod.isTheOne(event.getEntity())) event.setDisplayName(NAME);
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
        Powers.tick(player);
        Armor.tick(player);
        Gifts.tick(player);
        if (!TrueOneAboveMod.isTheOne(player)) {
            // Power of JayRSky: a watered-down TheTrueOneAbove.
            if (Powers.hasAuthority(player)) {
                keep(player, MobEffects.DAMAGE_BOOST, 100, 40, 1);
                keep(player, MobEffects.DAMAGE_RESISTANCE, 100, 40, 1);
                keep(player, MobEffects.MOVEMENT_SPEED, 100, 40, 0);
                keep(player, MobEffects.REGENERATION, 100, 40, 0);
                keep(player, MobEffects.JUMP, 100, 40, 0);
            }
            return;
        }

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

    /** Boots of JayRSky: no fall damage. */
    @SubscribeEvent
    public void onFall(net.minecraftforge.event.entity.living.LivingFallEvent event) {
        if (event.getEntity() instanceof Player p && Armor.wears(p, net.minecraft.world.entity.EquipmentSlot.FEET)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onPlayerHurt(LivingAttackEvent event) {
        if (event.getEntity() instanceof Player p && TrueOneAboveMod.isTheOne(p)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onChat(ServerChatEvent event) {
        String message = event.getRawText().trim();
        if (!message.equalsIgnoreCase("Let there be light")) return;

        ServerPlayer player = event.getPlayer();
        if (!TrueOneAboveMod.isTheOne(player)) return;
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

    /** /trueoneabove dimensions: shows which wonderland.jar dimensions were found. */
    @SubscribeEvent
    public void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("trueoneabove")
                .then(Commands.literal("dimensions").executes(ctx -> {
                    var server = ctx.getSource().getServer();
                    StringBuilder sb = new StringBuilder();
                    for (ServerLevel l : Wonderland.candidates(server)) {
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(l.dimension().location());
                    }
                    String found = sb.length() == 0 ? "none (is wonderland.jar installed?)" : sb.toString();
                    ServerLevel picked = Wonderland.pick(server, null);
                    ctx.getSource().sendSuccess(() -> Component.literal("Wonderland dimensions: " + found
                            + (picked == null ? "" : "\nCurrently sending victims to: " + picked.dimension().location())), false);
                    StringBuilder all = new StringBuilder();
                    for (var k : server.levelKeys()) {
                        if (k.location().getNamespace().equals("minecraft")) continue;
                        if (all.length() > 0) all.append(", ");
                        all.append(k.location());
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal("All modded dimensions: "
                            + (all.length() == 0 ? "none" : all)), false);
                    return Command.SINGLE_SUCCESS;
                }))
                // lift Teto's curse (operators only)
                .then(Commands.literal("tetocure").requires(src -> src.hasPermission(2))
                        .executes(ctx -> {
                            com.trueoneabove.teto.TetoCurse.cure(ctx.getSource().getPlayerOrException());
                            ctx.getSource().sendSuccess(() -> Component.literal("§dTeto gives your hearts back."), true);
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("targets", net.minecraft.commands.arguments.EntityArgument.players())
                                .executes(ctx -> {
                                    var targets = net.minecraft.commands.arguments.EntityArgument.getPlayers(ctx, "targets");
                                    for (ServerPlayer t : targets) com.trueoneabove.teto.TetoCurse.cure(t);
                                    ctx.getSource().sendSuccess(() -> Component.literal("§dTeto's curse lifted from "
                                            + targets.size() + " player(s)."), true);
                                    return targets.size();
                                }))));
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) { resetState(); }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) { resetState(); }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        creativeTimers.remove(event.getEntity().getUUID());
        Reality.forget(event.getEntity().getUUID());
        Wonderland.forget(event.getEntity().getUUID());
        Domain.forget(event.getEntity().getUUID());
        Powers.forget(event.getEntity().getUUID());
        Will.forget(event.getEntity().getUUID());
        Armor.forget(event.getEntity().getUUID());
        UniverseCut.forget(event.getEntity().getUUID());
        com.trueoneabove.teto.TetoCurse.forget(event.getEntity().getUUID());
    }

    /** Static fields outlive a world in singleplayer, so clear them whenever a world starts or stops. */
    private static void resetState() {
        freezeTicks = 0;
        creativeTimers.clear();
        Reality.reset();
        Wonderland.reset();
        Domain.reset();
        Powers.reset();
        Will.reset();
        Armor.reset();
        UniverseCut.reset();
        WonderlandLink.reset();
        com.trueoneabove.teto.TetoCurse.reset();
        Monolith.reset();
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) Powers.onLogin(sp);
    }

    @SubscribeEvent
    public void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer sp && event.getTarget() instanceof Player target) {
            Powers.onStartTracking(sp, target);
        }
    }

    /**
     * CI smoke test: with TOA_SMOKE=true the dedicated server generates part of JayRSky, finds a landing spot,
     * prints TOA_SMOKE_OK and shuts down. Proves the dimension JSON loads and generates without crashing.
     */
    @SubscribeEvent
    public void onServerStarted(net.minecraftforge.event.server.ServerStartedEvent event) {
        if (!"true".equals(System.getenv("TOA_SMOKE"))) return;
        var server = event.getServer();
        var log = com.mojang.logging.LogUtils.getLogger();
        ServerLevel sky = server.getLevel(ModContent.JAYRSKY);
        if (sky == null) {
            log.error("TOA_SMOKE_FAIL: JayRSky dimension missing");
        } else {
            for (int cx = -2; cx <= 2; cx++) for (int cz = -2; cz <= 2; cz++) sky.getChunk(cx, cz);
            log.info("TOA_SMOKE_OK JayRSky generated; landing spot " + Wonderland.probe(sky)
                    + "; levels " + server.levelKeys());
        }
        // YuyoUru: its terrain settings load and generate Teto ground
        ServerLevel yu = server.getLevel(ModContent.YUYOURU);
        if (yu == null) {
            log.error("TOA_SMOKE_YUYOURU_FAIL: dimension missing");
        } else {
            int teto = 0, columns = 0;
            for (int cx = -2; cx <= 2; cx++) {
                for (int cz = -2; cz <= 2; cz++) {
                    var chunk = yu.getChunk(cx, cz);
                    for (int lx = 0; lx < 16; lx += 4) {
                        for (int lz = 0; lz < 16; lz += 4) {
                            columns++;
                            int top = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, lx, lz);
                            // the ground under any cherry tree is Teto grass
                            for (int y = top; y > top - 16 && y > yu.getMinBuildHeight(); y--) {
                                var st = chunk.getBlockState(new net.minecraft.core.BlockPos((cx << 4) + lx, y, (cz << 4) + lz));
                                if (st.isAir()) continue;
                                var key = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(st.getBlock());
                                if (key != null && key.getNamespace().equals(TrueOneAboveMod.MODID)) { teto++; break; }
                            }
                        }
                    }
                }
            }
            if (teto * 10 >= columns * 8) log.info("TOA_SMOKE_YUYOURU_OK teto-topped columns " + teto + "/" + columns
                    + "; landing spot " + Wonderland.probe(yu));
            else log.error("TOA_SMOKE_YUYOURU_FAIL only " + teto + "/" + columns + " columns topped with Teto blocks");
        }
        // keep ticking until the Will has copied two Nether chunks into the Overworld
        Will.startSmoke(server);
        smokeTicks = 1;
    }

    private static int smokeTicks;

    private static void smokeTick(net.minecraft.server.MinecraftServer server) {
        if (smokeTicks <= 0) return;
        smokeTicks++;
        if ((Will.smokeState >= 2 && Monolith.done()) || smokeTicks > 2400) {
            var log = com.mojang.logging.LogUtils.getLogger();
            if (Will.smokeState == 2) log.info("TOA_SMOKE_WILL_OK " + Will.smokeReport + " ticks=" + smokeTicks);
            else log.error("TOA_SMOKE_WILL_FAIL state=" + Will.smokeState + " " + Will.smokeReport);
            if (Monolith.done() && Monolith.placed() > 1000) log.info("TOA_SMOKE_MONOLITH_OK placed=" + Monolith.placed());
            else log.error("TOA_SMOKE_MONOLITH_FAIL placed=" + Monolith.placed());
            smokeTicks = 0;
            server.halt(false);
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Reality.tick();
        Will.tick(event.getServer());
        UniverseCut.tick();
        WonderlandLink.tick();
        if (event.getServer().getTickCount() % 20 == 0) WonderlandOptimizer.refresh();
        Monolith.tick(event.getServer());
        smokeTick(event.getServer());
        Domain.tick();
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
