package com.trueoneabove;

import com.trueoneabove.event.*;
import com.trueoneabove.teto.TetoCurse;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ServerLevelAccessor;

/** Hooks the mod's handlers into Fabric's events (and the mod's own mixins, for the few Fabric has no event for). */
public final class Events {
    private Events() {}

    private static final ServerEvents SERVER = new ServerEvents();
    private static final WonderlandLink LINK = new WonderlandLink();
    private static final WonderlandOptimizer OPTIMIZER = new WonderlandOptimizer();
    private static final TetoCurse TETO = new TetoCurse();

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(s -> { TrueOneAboveMod.setServer(s); SERVER.onServerStarting(new ServerStartingEvent(s)); });
        ServerLifecycleEvents.SERVER_STARTED.register(s -> { FixedClocks.apply(s); SERVER.onServerStarted(new ServerStartedEvent(s)); });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> SERVER.onServerStopping(new ServerStoppingEvent(s)));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { SERVER.onServerStopped(new ServerStoppedEvent(s)); TrueOneAboveMod.setServer(null); });

        ServerTickEvents.END_SERVER_TICK.register(s -> {
            // players first (Forge ran them inside the level tick), then the rest of the mod's per-tick work
            for (ServerPlayer p : s.getPlayerList().getPlayers()) {
                TickEvent.PlayerTickEvent ev = new TickEvent.PlayerTickEvent(TickEvent.Phase.END, p);
                SERVER.onPlayerTick(ev);
                TETO.onPlayerTick(ev);
            }
            SERVER.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END, s));
        });

        CommandRegistrationCallback.EVENT.register((d, ctx, sel) -> SERVER.onCommands(new RegisterCommandsEvent(d, ctx)));

        ServerPlayConnectionEvents.JOIN.register((h, sender, s) -> SERVER.onLogin(new PlayerEvent.PlayerLoggedInEvent(h.player)));
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> SERVER.onLogout(new PlayerEvent.PlayerLoggedOutEvent(h.player)));
        EntityTrackingEvents.START_TRACKING.register((e, p) -> SERVER.onStartTracking(new PlayerEvent.StartTracking(p, e)));

        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((msg, sender, params) -> {
            ServerChatEvent ev = new ServerChatEvent(sender, msg.signedContent());
            SERVER.onChat(ev);
            if (ev.getMessage() == null) return true;
            // the words were spoken: everyone sees the replaced line instead
            sender.level().getServer().getPlayerList().broadcastSystemMessage(
                    Component.literal("<").append(sender.getDisplayName()).append("> ").append(ev.getMessage()), false);
            return false;
        });

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, src, amount) -> {
            LivingAttackEvent ev = new LivingAttackEvent(e, src, amount);
            LINK.onAttack(ev);
            if (!ev.isCanceled()) SERVER.onPlayerHurt(ev);
            if (!ev.isCanceled() && src.is(DamageTypeTags.IS_FALL)) {
                LivingFallEvent fall = new LivingFallEvent(e);
                SERVER.onFall(fall);
                if (fall.isCanceled()) return false;
            }
            return !ev.isCanceled();
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((e, src) -> {
            LivingDropsEvent ev = new LivingDropsEvent(e, src);
            LINK.onDrops(ev);
            for (ItemEntity it : ev.getDrops()) e.level().addFreshEntity(it);
        });

        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) ->
                LINK.onBreak(new BlockEvent.BreakEvent(level, pos, state, player)));

        LootTableEvents.MODIFY.register((key, table, source, registries) -> LINK.onLootLoad(key.identifier(), table));

        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            TETO.onAttack(new AttackEntityEvent(player, target));
            return InteractionResult.PASS;
        });
    }

    // ------------------------------------------------------------ called from the mod's mixins

    /** Start of a living entity's tick. True cancels the tick. */
    public static boolean livingTick(LivingEntity e) {
        if (e.level().isClientSide()) return false;
        LivingEvent.LivingTickEvent ev = new LivingEvent.LivingTickEvent(e);
        OPTIMIZER.onLivingTick(ev);
        if (!ev.isCanceled()) SERVER.onLivingTick(ev);
        return ev.isCanceled();
    }

    /** Damage about to be taken (before armor). */
    public static float hurt(LivingEntity e, DamageSource src, float amount) {
        LivingHurtEvent ev = new LivingHurtEvent(e, src, amount);
        LINK.onHurt(ev);
        return ev.getAmount();
    }

    public static Component displayName(Player p, Component name) {
        PlayerEvent.NameFormat ev = new PlayerEvent.NameFormat(p, name);
        SERVER.onNameFormat(ev);
        return ev.getDisplayname();
    }

    public static Component tabListName(Player p, Component name) {
        PlayerEvent.TabListNameFormat ev = new PlayerEvent.TabListNameFormat(p, name);
        SERVER.onTabListName(ev);
        return ev.getDisplayName();
    }

    public static void finalizeSpawn(Mob mob, ServerLevelAccessor level, EntitySpawnReason why) {
        LINK.onFinalizeSpawn(new MobSpawnEvent.FinalizeSpawn(mob, level, why));
    }
}
