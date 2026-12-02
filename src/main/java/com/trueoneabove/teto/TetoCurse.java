package com.trueoneabove.teto;

import com.trueoneabove.TrueOneAboveMod;
import com.trueoneabove.WonderlandOptimizer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Teto's curse.
 *  - Every Teto armor piece you put on takes hearts away, permanently: each of the four slots takes a quarter
 *    of everything above 1 heart (4.5 hearts' worth of health on a normal 10-heart player). With all four
 *    you're left with 1 heart. Taking the armor off doesn't give them back; dying doesn't either.
 *    Operators can lift it with /trueoneabove tetocure.
 *  - Every hit with a Teto weapon (sword or axe) costs the one holding it a heart, through any armor.
 *  - While you wear Teto armor, the creatures of wonderland.jar keep appearing around you, every kind in turn
 *    until all of them have come; the more pieces you wear, the faster they come.
 */
public final class TetoCurse {
    /** Slots already taken by the curse, as bits (head, chest, legs, feet). Survives death via Forge's persisted tag. */
    private static final String TAG = "trueoneabove_teto_curse";
    private static final UUID HEALTH_ID = UUID.fromString("7e70c0de-7e70-4e70-8e70-7e70c0de0001");
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    public static final ResourceKey<DamageType> CURSE_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(TrueOneAboveMod.MODID, "teto_curse"));

    /** Most Wonderland creatures the armor will call around a player at once. */
    private static final int CROWD = com.trueoneabove.Platform.ANDROID ? 20 : 30;

    private static final Map<UUID, Integer> NEXT_TYPE = new HashMap<>();
    private static final Map<UUID, Integer> SPAWN_TIMER = new HashMap<>();
    private static List<EntityType<?>> wonderTypes;

    // ------------------------------------------------------------------ the curse on health

    private static int cursedMask(Player p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt(TAG);
    }

    private static void setCursedMask(Player p, int mask) {
        CompoundTag persisted = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putInt(TAG, mask);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    /** Makes the max-health modifier match the curse. */
    private static void applyHealth(ServerPlayer sp, int mask) {
        AttributeInstance maxHp = sp.getAttribute(Attributes.MAX_HEALTH);
        if (maxHp == null) return;
        int n = Integer.bitCount(mask & 15);
        double room = Math.max(0.0D, maxHp.getBaseValue() - 2.0D);
        double amount = -room * n / 4.0D;
        AttributeModifier cur = maxHp.getModifier(HEALTH_ID);
        if (n == 0) {
            if (cur != null) maxHp.removeModifier(HEALTH_ID);
            return;
        }
        if (cur == null || cur.getAmount() != amount) {
            if (cur != null) maxHp.removeModifier(HEALTH_ID);
            maxHp.addPermanentModifier(new AttributeModifier(HEALTH_ID, "Teto's curse", amount, AttributeModifier.Operation.ADDITION));
        }
        if (sp.getHealth() > sp.getMaxHealth()) sp.setHealth(sp.getMaxHealth());
    }

    /** Lifts the curse (operator command). */
    public static void cure(ServerPlayer sp) {
        setCursedMask(sp, 0);
        applyHealth(sp, 0);
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer sp)) return;
        if ((sp.tickCount % 5) != 0) return;
        long t = System.nanoTime();
        curseTick(sp);
        com.trueoneabove.Perf.SERVER.add(com.trueoneabove.Perf.S_TETO, t);
    }

    private static void curseTick(ServerPlayer sp) {
        int worn = 0;
        for (int i = 0; i < 4; i++) if (sp.getItemBySlot(SLOTS[i]).getItem() instanceof TetoArmorItem) worn |= 1 << i;
        int mask = cursedMask(sp);
        if ((mask | worn) != mask) {
            int fresh = (mask | worn) & ~mask;
            mask |= worn;
            setCursedMask(sp, mask);
            int left = Integer.bitCount(mask & 15);
            sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.WITHER_HURT, SoundSource.PLAYERS, 0.8F, 1.6F);
            sp.sendSystemMessage(Component.literal(left >= 4
                    ? "§4Teto has taken every heart but one. They won't come back."
                    : "§4Teto takes " + (Integer.bitCount(fresh) > 1 ? "more of " : "") + "your hearts. They won't come back. ("
                    + left + "/4)"));
        }
        if (mask != 0) applyHealth(sp, mask);
        if (worn != 0) callWonderland(sp, Integer.bitCount(worn));
        else SPAWN_TIMER.remove(sp.getUUID());
    }

    // ------------------------------------------------------------------ the weapons bite back

    private static DamageSource curseSource(Player p) {
        return new DamageSource(p.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(CURSE_DAMAGE));
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        Player p = event.getEntity();
        if (p.level().isClientSide || !(p.getMainHandItem().getItem() instanceof TetoWeapon)) return;
        p.hurt(curseSource(p), 2.0F);
    }

    // ------------------------------------------------------------------ every creature of Wonderland

    private static List<EntityType<?>> wonderTypes() {
        if (wonderTypes == null) {
            List<EntityType<?>> list = new ArrayList<>();
            for (EntityType<?> t : ForgeRegistries.ENTITY_TYPES) {
                if (WonderlandOptimizer.isWonderland(t) && t.getCategory() != MobCategory.MISC && t.canSummon()) list.add(t);
            }
            list.sort(Comparator.comparing(t -> String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(t))));
            wonderTypes = list;
        }
        return wonderTypes;
    }

    /** Every 10 seconds with one piece, every 2.5 with all four: the next kind of Wonderland creature appears. */
    private static void callWonderland(ServerPlayer sp, int pieces) {
        List<EntityType<?>> types = wonderTypes();
        if (types.isEmpty()) return;
        int timer = SPAWN_TIMER.getOrDefault(sp.getUUID(), 0) + 5;
        if (timer < 200 / pieces) { SPAWN_TIMER.put(sp.getUUID(), timer); return; }
        SPAWN_TIMER.put(sp.getUUID(), 0);
        ServerLevel level = sp.serverLevel();
        int around = level.getEntitiesOfClass(Mob.class, new AABB(sp.blockPosition()).inflate(48.0D),
                m -> WonderlandOptimizer.isWonderland(m.getType())).size();
        if (around >= CROWD) return;
        int idx = NEXT_TYPE.getOrDefault(sp.getUUID(), 0);
        EntityType<?> type = types.get(Math.floorMod(idx, types.size()));
        NEXT_TYPE.put(sp.getUUID(), idx + 1);
        RandomSource r = sp.getRandom();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int tries = 0; tries < 12; tries++) {
            double ang = r.nextDouble() * Math.PI * 2.0D, dist = 6.0D + r.nextDouble() * 10.0D;
            int x = (int) Math.floor(sp.getX() + Math.cos(ang) * dist), z = (int) Math.floor(sp.getZ() + Math.sin(ang) * dist);
            if (!level.hasChunkAt(p.set(x, sp.getBlockY(), z))) continue;
            for (int y = sp.getBlockY() + 6; y >= sp.getBlockY() - 10; y--) {
                p.set(x, y - 1, z);
                if (!level.getBlockState(p).isFaceSturdy(level, p, Direction.UP)) continue;
                if (!level.noCollision(type.getAABB(x + 0.5D, y, z + 0.5D))) continue;
                try {
                    if (type.spawn(level, new BlockPos(x, y, z), MobSpawnType.EVENT) != null) {
                        level.playSound(null, x + 0.5D, y, z + 0.5D, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.6F, 0.6F);
                        return;
                    }
                } catch (RuntimeException e) {
                    // some creature refused to be summoned this way: skip it from now on
                    types.remove(type);
                    return;
                }
                break;
            }
        }
    }

    public static void forget(UUID id) {
        NEXT_TYPE.remove(id);
        SPAWN_TIMER.remove(id);
    }

    public static void reset() {
        NEXT_TYPE.clear();
        SPAWN_TIMER.clear();
        wonderTypes = null;
    }
}
