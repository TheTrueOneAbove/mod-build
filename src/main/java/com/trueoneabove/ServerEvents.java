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
        if (TrueOneAboveMod.isTheAccount(event.getEntity())) event.setDisplayname(NAME);
    }

    @SubscribeEvent
    public void onTabListName(PlayerEvent.TabListNameFormat event) {
        if (TrueOneAboveMod.isTheAccount(event.getEntity())) event.setDisplayName(NAME);
    }

    @SubscribeEvent
    public void onFlarialPunch(net.minecraftforge.event.entity.player.AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && FlarialForm.active(p)) FlarialForm.mark(p, event.getTarget());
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
        long t = System.nanoTime();
        playerTick((ServerPlayer) event.player);
        Perf.SERVER.add(Perf.S_PLAYERS, t);
    }

    private static void playerTick(ServerPlayer player) {
        // the arena's golden deagle never needs a reload: keep its magazine full while held
        net.minecraft.nbt.CompoundTag gun = player.getMainHandItem().getTag();
        if (gun != null && "tacz:deagle_golden".equals(gun.getString("GunId")) && gun.getInt("GunCurrentAmmoCount") < 9) {
            gun.putInt("GunCurrentAmmoCount", 9);
            gun.putBoolean("HasBulletInBarrel", true);
        }
        Powers.tick(player);
        Armor.tick(player);
        Gifts.tick(player);
        Below.tick(player);
        tickCreative(player);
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
        if (FlarialForm.active(player)) { // as Flarial their body can be beaten: no god-mode resistance or regeneration
            for (MobEffect god : new MobEffect[]{MobEffects.DAMAGE_RESISTANCE, MobEffects.REGENERATION}) {
                MobEffectInstance cur = player.getEffect(god);
                if (cur != null && cur.getAmplifier() >= 4) player.removeEffect(god);
            }
        } else {
            keep(player, MobEffects.DAMAGE_RESISTANCE, 100, 40, 254);
            keep(player, MobEffects.REGENERATION, 100, 40, 254);
        }
        keep(player, MobEffects.SATURATION, 100, 40, 254);
        keep(player, MobEffects.NIGHT_VISION, 400, 240, 0);
    }

    /** "Let there be light": back to survival when the light fades. */
    private static void tickCreative(ServerPlayer player) {
        if (creativeTimers.isEmpty()) return;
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

    /** First trip into the JayRSky arena: equip Atlas armor (old armor goes to the inventory) and, with TACZ, a golden deagle + infinite ammo box. */
    @SubscribeEvent
    public void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !event.getTo().location().toString().equals("illusioner:corrupted_void")) return;
        net.minecraft.nbt.CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (kept.getBoolean("trueoneabove.arenaKit2")) return; // "2": the kit grew, so earlier players get it once more
        kept.putBoolean("trueoneabove.arenaKit2", true);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);

        var slots = new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
        var atlas = new net.minecraft.world.item.Item[]{ModContent.ATLAS_HELMET.get(), ModContent.ATLAS_CHESTPLATE.get(),
                ModContent.ATLAS_LEGGINGS.get(), ModContent.ATLAS_BOOTS.get()};
        for (int i = 0; i < 4; i++) {
            net.minecraft.world.item.ItemStack old = p.getItemBySlot(slots[i]);
            p.setItemSlot(slots[i], new net.minecraft.world.item.ItemStack(atlas[i]));
            if (!old.isEmpty()) p.getInventory().placeItemBackInInventory(old); // drops it if the inventory is full
        }
        net.minecraft.world.item.ItemStack sword = new net.minecraft.world.item.ItemStack(ModContent.ATLAS_SWORD.get());
        sword.enchant(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 5);
        sword.enchant(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING, 3);
        sword.enchant(net.minecraft.world.item.enchantment.Enchantments.MENDING, 1);
        sword.enchant(net.minecraft.world.item.enchantment.Enchantments.MOB_LOOTING, 3);
        sword.enchant(net.minecraft.world.item.enchantment.Enchantments.FIRE_ASPECT, 2);
        sword.enchant(net.minecraft.world.item.enchantment.Enchantments.KNOCKBACK, 2);
        sword.enchant(net.minecraft.world.item.enchantment.Enchantments.SWEEPING_EDGE, 3);
        sword.enchant(ModContent.ATLAS_EDGE.get(), 1);
        sword.enchant(ModContent.ATLAS_SUNDER.get(), 1);
        p.getInventory().placeItemBackInInventory(sword);
        p.getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE, 64));
        if (net.minecraftforge.fml.ModList.get().isLoaded("tacz")) {
            var items = net.minecraftforge.registries.ForgeRegistries.ITEMS;
            net.minecraft.world.item.ItemStack gun = new net.minecraft.world.item.ItemStack(items.getValue(new net.minecraft.resources.ResourceLocation("tacz", "modern_kinetic_gun")));
            gun.getOrCreateTag().putString("GunId", "tacz:deagle_golden");
            gun.getOrCreateTag().putString("GunFireMode", "SEMI");
            gun.getOrCreateTag().putInt("GunCurrentAmmoCount", 9);
            gun.getOrCreateTag().putBoolean("HasBulletInBarrel", true);
            net.minecraft.world.item.ItemStack ammo = new net.minecraft.world.item.ItemStack(items.getValue(new net.minecraft.resources.ResourceLocation("tacz", "ammo_box")));
            ammo.getOrCreateTag().putBoolean("AllTypeCreative", true); // TACZ: infinite reloads for any gun
            p.getInventory().placeItemBackInInventory(gun);
            p.getInventory().placeItemBackInInventory(ammo);
        }
    }

    @SubscribeEvent
    public void onPlayerHurt(LivingAttackEvent event) {
        // TheTrueOneAbove can't be hurt; neither can anyone while their Gate of Babylon is open
        // ...except inside the JayRSky (Illusioner) boss arena, so the fight is real
        // ...and while they are Flarial: his body is theirs, and it can be beaten
        if (event.getEntity() instanceof Player p && (TrueOneAboveMod.isTheOne(p) || Gate.isActive(p.getUUID()))
                && !FlarialForm.active(p) && !p.level().dimension().location().toString().equals("illusioner:corrupted_void")) {
            event.setCanceled(true);
        }
        // Flarial (the player's own body boss) and his summons never hurt the one wearing him
        if (event.getEntity() instanceof Player p && (FlarialForm.ownPuppet(p, event.getSource().getEntity())
                || FlarialForm.ownPuppet(p, event.getSource().getDirectEntity())
                || (event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_FALL) && FlarialForm.shielded(p)))) {
            event.setCanceled(true);
        }
        // a hit on his body lands on the player wearing him
        if (FlarialForm.anyActive() && FlarialForm.forwardHit(event.getEntity(), event.getSource(), event.getAmount())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onChat(ServerChatEvent event) {
        String message = event.getRawText().trim();
        if (!message.replaceAll("[^A-Za-z ]", "").trim().equalsIgnoreCase("Let there be light")) return;

        ServerPlayer player = event.getPlayer();
        // the account holds no power in a world until it has said these words once
        if (TrueOneAboveMod.isTheAccount(player)) Below.awaken(player.server, player.getUUID());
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
        // /below (player): grant TheTrueOneAbove's power while they wear Flarial or Atlas armor
        java.util.function.Predicate<net.minecraft.commands.CommandSourceStack> may = src -> src.hasPermission(2)
                || (src.getEntity() instanceof Player pl && TrueOneAboveMod.isTheAccount(pl) && Below.awake(pl));
        var belowNode = event.getDispatcher().register(Commands.literal("below").requires(may)
                .then(Commands.argument("players", net.minecraft.commands.arguments.GameProfileArgument.gameProfile())
                        .executes(ctx -> {
                            int n = 0;
                            for (var gp : net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(ctx, "players")) {
                                if (Below.grant(ctx.getSource().getServer(), gp.getId())) n++;
                                ServerPlayer t = ctx.getSource().getServer().getPlayerList().getPlayer(gp.getId());
                                if (t != null) t.sendSystemMessage(Component.literal(
                                        "§fTheTrueOneAbove grants you their power. Wear Flarial or Atlas armor to hold it."));
                            }
                            final int fn = n;
                            ctx.getSource().sendSuccess(() -> Component.literal("§fGranted TheTrueOneAbove's power to " + fn
                                    + " player(s). They hold it while wearing Flarial or Atlas armor."), true);
                            return Math.max(1, n);
                        }))
                .then(Commands.literal("revoke")
                        .then(Commands.argument("players", net.minecraft.commands.arguments.GameProfileArgument.gameProfile())
                                .executes(ctx -> {
                                    int n = 0;
                                    for (var gp : net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(ctx, "players")) {
                                        if (Below.revoke(ctx.getSource().getServer(), gp.getId())) n++;
                                    }
                                    final int fn = n;
                                    ctx.getSource().sendSuccess(() -> Component.literal("§7Took TheTrueOneAbove's power back from "
                                            + fn + " player(s)."), true);
                                    return Math.max(1, n);
                                })))
                .then(Commands.literal("list").executes(ctx -> {
                    var cache = ctx.getSource().getServer().getProfileCache();
                    StringBuilder sb = new StringBuilder();
                    for (UUID id : Below.list()) {
                        if (sb.length() > 0) sb.append(", ");
                        String name = cache == null ? null : cache.get(id).map(com.mojang.authlib.GameProfile::getName).orElse(null);
                        sb.append(name == null ? id.toString() : name);
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal("Holding TheTrueOneAbove's power (with the armor on): "
                            + (sb.length() == 0 ? "nobody" : sb)), false);
                    return Command.SINGLE_SUCCESS;
                })));
        event.getDispatcher().register(Commands.literal("Below").requires(may).redirect(belowNode));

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
                // where the mod's time goes (server, and this game's client in singleplayer)
                .then(Commands.literal("perf").executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal("§6" + Perf.SERVER.report()), false);
                    if (Perf.CLIENT_FRAME.hasData()) {
                        ctx.getSource().sendSuccess(() -> Component.literal("§b" + Perf.CLIENT_FRAME.report()), false);
                        ctx.getSource().sendSuccess(() -> Component.literal("§b" + Perf.CLIENT_TICK.report()), false);
                    }
                    return Command.SINGLE_SUCCESS;
                }))
                // give back the one Gate of Babylon (operators only)
                .then(Commands.literal("gatereset").requires(src -> src.hasPermission(2))
                        .executes(ctx -> {
                            Gate.setSpent(ctx.getSource().getPlayerOrException(), false);
                            ctx.getSource().sendSuccess(() -> Component.literal("§6The Gate of Babylon can open once more."), true);
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("targets", net.minecraft.commands.arguments.EntityArgument.players())
                                .executes(ctx -> {
                                    var targets = net.minecraft.commands.arguments.EntityArgument.getPlayers(ctx, "targets");
                                    for (ServerPlayer t : targets) Gate.setSpent(t, false);
                                    ctx.getSource().sendSuccess(() -> Component.literal("§6The Gate of Babylon can open once more for "
                                            + targets.size() + " player(s)."), true);
                                    return targets.size();
                                })))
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
        Below.forget(event.getEntity().getUUID());
        Gate.forget(event.getEntity().getUUID());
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
        Load.reset();
        Below.reset();
        Gate.reset();
        Crater.reset();
        com.trueoneabove.teto.TetoCurse.reset();
        Monolith.reset();
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            Powers.onLogin(sp);
            Below.syncTo(sp);
        }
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
        Below.load(event.getServer());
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
        Crater.startSmoke(server);
        smokeTicks = 1;
    }

    private static int smokeTicks;

    private static void smokeTick(net.minecraft.server.MinecraftServer server) {
        if (smokeTicks <= 0) return;
        smokeTicks++;
        if ((Will.smokeState >= 2 && Monolith.done() && Crater.smokeState >= 2 && Crater.riftSmokeState >= 2) || smokeTicks > 2400) {
            var log = com.mojang.logging.LogUtils.getLogger();
            if (Will.smokeState == 2) log.info("TOA_SMOKE_WILL_OK " + Will.smokeReport + " ticks=" + smokeTicks);
            else log.error("TOA_SMOKE_WILL_FAIL state=" + Will.smokeState + " " + Will.smokeReport);
            if (Monolith.done() && Monolith.placed() > 1000) log.info("TOA_SMOKE_MONOLITH_OK placed=" + Monolith.placed());
            else log.error("TOA_SMOKE_MONOLITH_FAIL placed=" + Monolith.placed());
            if (Crater.smokeState == 2) log.info("TOA_SMOKE_CRATER_OK " + Crater.smokeReport);
            else log.error("TOA_SMOKE_CRATER_FAIL state=" + Crater.smokeState + " " + Crater.smokeReport);
            if (Crater.riftSmokeState == 2) log.info("TOA_SMOKE_RIFT_OK " + Crater.riftSmokeReport);
            else log.error("TOA_SMOKE_RIFT_FAIL state=" + Crater.riftSmokeState + " " + Crater.riftSmokeReport);
            smokeTicks = 0;
            server.halt(false);
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        Perf perf = Perf.SERVER;
        long t = System.nanoTime(); Reality.tick(); perf.add(Perf.S_HOLES, t);
        t = System.nanoTime(); Will.tick(server); perf.add(Perf.S_WILL, t);
        t = System.nanoTime(); WonderlandLink.tick(); perf.add(Perf.S_SPAWNS, t);
        t = System.nanoTime(); Gate.tick(server); perf.add(Perf.S_GATE, t);
        t = System.nanoTime(); Crater.tick(); perf.add(Perf.S_CRATER, t);
        if (server.getTickCount() % 20 == 0) { Load.refresh(server); WonderlandOptimizer.refresh(); }
        t = System.nanoTime(); Monolith.tick(server); perf.add(Perf.S_MONOLITH, t);
        smokeTick(server);
        FlarialForm.tick(server);
        GodForm.tick(server);
        t = System.nanoTime(); Domain.tick(); perf.add(Perf.S_DOMAIN, t);
        t = System.nanoTime(); freeze(server); perf.add(Perf.S_FREEZE, t);
        // everything the mod did this tick (player and mob handlers ran earlier in the same tick)
        perf.end();
    }

    /** "Let there be light": everything that isn't alive hangs still for a few seconds. */
    private static void freeze(net.minecraft.server.MinecraftServer server) {
        if (freezeTicks <= 0) return;
        freezeTicks--;
        if (freezeTicks <= 0) {
            // give gravity back only to what the freeze took it from (not to armor stands etc. that float on purpose)
            for (Entity entity : FROZEN.keySet()) if (entity.isAlive()) entity.setNoGravity(false);
            FROZEN.clear();
            return;
        }
        // only dimensions someone is in: no need to walk the entities of ~50 empty Wonderland dimensions
        for (ServerLevel level : server.getAllLevels()) {
            if (level.players().isEmpty()) continue;
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof Player || entity instanceof LivingEntity) continue;
                if (!entity.isNoGravity()) { entity.setNoGravity(true); FROZEN.put(entity, Boolean.TRUE); }
                if (FROZEN.containsKey(entity)) entity.setDeltaMovement(Vec3.ZERO);
            }
        }
    }

    /** Non-living entities the freeze took gravity from (weak: never keeps a removed entity alive). */
    private static final java.util.Map<Entity, Boolean> FROZEN = new java.util.WeakHashMap<>();

    @SubscribeEvent
    public void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (freezeTicks > 0 && !(event.getEntity() instanceof Player)) {
            event.setCanceled(true);
        }
    }
}
