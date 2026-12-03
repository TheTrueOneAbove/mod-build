package com.trueoneabove;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Ties this mod into wonderland.jar (mod id "the_wonderland") and the rest of the world:
 *  - wearing Flarial / Atlas armor (or a Ward) makes Wonderland mobs spawn ten times as often around you;
 *  - mini Flarial / Atlas shards turn up in dungeon, temple and treasure chests, and in Wonderland's chests;
 *  - the Protection of JayRSky (from the shards) softens every hit.
 */
public final class WonderlandLink {
    /** Each natural Wonderland spawn near an armored player brings this many more: 1 + 9 = ten times. */
    private static final int EXTRA = 9;
    /** Stop multiplying once this many Wonderland mobs are already around. */
    private static final int CROWD = Platform.ANDROID ? 30 : 45;

    /** {@code copies} more of {@code type} near {@code at}; {@code wonderCrowd}: count only Wonderland mobs for the cap. */
    private record Pending(ServerLevel level, EntityType<?> type, BlockPos at, int copies, boolean wonderCrowd) {}

    /** YuyoUru: every natural spawn brings 3 more (4x the spawns), up to this many mobs around. */
    private static final int YUYO_EXTRA = 3, YUYO_CROWD = Platform.ANDROID ? 25 : 40;

    private static final List<Pending> PENDING = new ArrayList<>();

    public static boolean isWonderlandMob(EntityType<?> type) { return WonderlandOptimizer.isWonderland(type); }

    @SubscribeEvent
    public void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        MobSpawnType why = event.getSpawnType();
        if (why != MobSpawnType.NATURAL && why != MobSpawnType.CHUNK_GENERATION) return;
        Mob mob = event.getEntity();
        ServerLevel level = event.getLevel().getLevel();
        if (level == null) return;
        // queued: spawning more mobs from inside the spawner's own callback is asking for trouble
        if (ModContent.isYuyoUru(level)) PENDING.add(new Pending(level, mob.getType(), mob.blockPosition(), YUYO_EXTRA, false));
        if (!isWonderlandMob(mob.getType())) return;
        Player near = level.getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), 64.0D,
                e -> e instanceof Player p && !p.isSpectator() && Armor.pieces(p) > 0);
        if (near == null) return;
        PENDING.add(new Pending(level, mob.getType(), mob.blockPosition(), EXTRA, true));
    }

    /** Called at the end of every server tick. */
    public static void tick() {
        if (PENDING.isEmpty()) return;
        // a server that's already behind doesn't get ten times the mobs
        if (Load.stressed()) { PENDING.clear(); return; }
        List<Pending> todo = new ArrayList<>(PENDING);
        PENDING.clear();
        for (Pending p : todo) {
            int around = p.level.getEntitiesOfClass(Mob.class, new AABB(p.at).inflate(48.0D),
                    m -> !p.wonderCrowd || isWonderlandMob(m.getType())).size();
            int budget = Math.min(p.copies, (p.wonderCrowd ? CROWD : YUYO_CROWD) - around);
            RandomSource r = p.level.random;
            for (int i = 0, tries = 0; i < budget && tries < p.copies * 4; tries++) {
                int x = p.at.getX() + r.nextInt(17) - 8, z = p.at.getZ() + r.nextInt(17) - 8;
                if (!p.level.hasChunkAt(new BlockPos(x, p.at.getY(), z))) continue;
                BlockPos at = new BlockPos(x, p.at.getY(), z);
                // same height band as the original; fall back to the surface
                if (!p.level.getBlockState(at).isAir() || p.level.getBlockState(at.below()).isAir()) {
                    at = p.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
                    if (Math.abs(at.getY() - p.at.getY()) > 12) continue;
                }
                @SuppressWarnings("unchecked")
                EntityType<Mob> type = (EntityType<Mob>) p.type;
                if (!SpawnPlacements.checkSpawnRules(type, p.level, MobSpawnType.NATURAL, at, r)) continue;
                if (!p.level.noCollision(type.getAABB(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D))) continue;
                // EVENT, not NATURAL, so the copies don't multiply again
                if (type.spawn(p.level, at, MobSpawnType.EVENT) != null) i++;
            }
        }
    }

    public static void reset() {
        PENDING.clear();
        DRILL_COOLDOWN.clear();
    }

    // ------------------------------------------------------------------ Teto's drills grow where Wonderland's trees fall

    private static final java.util.Map<java.util.UUID, Long> DRILL_COOLDOWN = new java.util.HashMap<>();

    /** Chopping a tree in any Wonderland dimension can make a Teto twin drill rise out of the ground nearby. */
    @SubscribeEvent
    public void onBreak(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !Wonderland.isWonderland(level)) return;
        if (!event.getState().is(net.minecraft.tags.BlockTags.LOGS) || event.getPlayer() == null) return;
        RandomSource r = level.random;
        if (r.nextInt(4) != 0) return;
        long now = level.getServer().getTickCount();
        Long last = DRILL_COOLDOWN.get(event.getPlayer().getUUID());
        if (last != null && now >= last && now - last < 100) return;
        DRILL_COOLDOWN.put(event.getPlayer().getUUID(), now);
        BlockPos log = event.getPos();
        // a few blocks away from the tree, on the ground, not on top of the player
        double ang = r.nextDouble() * Math.PI * 2.0D;
        int dx = (int) Math.round(Math.cos(ang) * (7 + r.nextInt(5))), dz = (int) Math.round(Math.sin(ang) * (7 + r.nextInt(5)));
        BlockPos base = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, log.offset(dx, 0, dz));
        if (Math.abs(base.getY() - log.getY()) > 16 || !level.hasChunkAt(base)) return;
        com.trueoneabove.teto.TetoFeatures.build(level, base, r, 10 + r.nextInt(9), 2.0f + r.nextFloat(), true);
        level.playSound(null, base, net.minecraft.sounds.SoundEvents.GRINDSTONE_USE, net.minecraft.sounds.SoundSource.BLOCKS, 2.0F, 0.6F);
        level.playSound(null, base, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, net.minecraft.sounds.SoundSource.BLOCKS, 2.0F, 0.8F);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CHERRY_LEAVES, base.getX() + 0.5D, base.getY() + 2.0D,
                base.getZ() + 0.5D, 40, 3.0D, 3.0D, 3.0D, 0.05D);
    }

    // ------------------------------------------------------------------ Wonderland's creatures carry JayRSky's shards

    /** Wonderland creatures killed by a player: 6% a mini shard; their bosses always drop a full Flarial or Atlas. */
    @SubscribeEvent
    public void onDrops(net.minecraftforge.event.entity.living.LivingDropsEvent event) {
        var e = event.getEntity();
        if (e.level().isClientSide || !isWonderlandMob(e.getType())) return;
        if (!(event.getSource().getEntity() instanceof Player)) return;
        RandomSource r = e.getRandom();
        boolean boss = e.getMaxHealth() >= 150.0F;
        net.minecraft.world.item.Item drop = null;
        int count = 1;
        if (boss) {
            drop = r.nextBoolean() ? ModContent.FLARIAL.get() : ModContent.ATLAS.get();
            count = 1 + r.nextInt(2);
        } else if (r.nextFloat() < 0.06F) {
            drop = r.nextBoolean() ? ModContent.MINI_FLARIAL_SHARD.get() : ModContent.MINI_ATLAS_SHARD.get();
        }
        if (drop == null) return;
        var item = new net.minecraft.world.entity.item.ItemEntity(e.level(), e.getX(), e.getY() + 0.5D, e.getZ(),
                new net.minecraft.world.item.ItemStack(drop, count));
        item.setDefaultPickUpDelay();
        event.getDrops().add(item);
    }

    // ------------------------------------------------------------------ shards in chests

    private static final Set<String> VANILLA_CHESTS = Set.of(
            "chests/simple_dungeon", "chests/abandoned_mineshaft", "chests/desert_pyramid", "chests/jungle_temple",
            "chests/stronghold_corridor", "chests/stronghold_library", "chests/buried_treasure", "chests/shipwreck_treasure",
            "chests/woodland_mansion", "chests/pillager_outpost", "chests/ancient_city", "chests/bastion_treasure",
            "chests/end_city_treasure", "chests/ruined_portal", "chests/nether_bridge", "chests/igloo_chest");

    @SubscribeEvent
    public void onLootLoad(LootTableLoadEvent event) {
        ResourceLocation id = event.getName();
        boolean vanilla = id.getNamespace().equals("minecraft") && VANILLA_CHESTS.contains(id.getPath());
        boolean wonder = id.getNamespace().equals(Wonderland.NAMESPACE) && id.getPath().startsWith("chests/");
        if (!vanilla && !wonder) return;
        float chance = wonder ? 0.45F : 0.22F;
        event.getTable().addPool(LootPool.lootPool()
                .name("trueoneabove_jayrsky_shards")
                .setRolls(ConstantValue.exactly(1))
                .when(LootItemRandomChanceCondition.randomChance(chance))
                .add(LootItem.lootTableItem(ModContent.MINI_FLARIAL_SHARD.get()).setWeight(1)
                        .apply(SetItemCountFunction.setCount(UniformGenerator.between(1, 2))))
                .add(LootItem.lootTableItem(ModContent.MINI_ATLAS_SHARD.get()).setWeight(1)
                        .apply(SetItemCountFunction.setCount(UniformGenerator.between(1, 2))))
                .build());
    }

    // ------------------------------------------------------------------ the Protection of JayRSky

    private static boolean shrugged(DamageSource src) {
        return src.is(DamageTypes.FALL) || src.is(DamageTypes.IN_FIRE) || src.is(DamageTypes.ON_FIRE)
                || src.is(DamageTypes.LAVA) || src.is(DamageTypes.HOT_FLOOR) || src.is(DamageTypes.DROWN)
                || src.is(DamageTypes.FREEZE) || src.is(DamageTypes.FLY_INTO_WALL);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onAttack(LivingAttackEvent event) {
        if (event.getEntity().hasEffect(ModContent.PROTECTION.get()) && shrugged(event.getSource())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onHurt(LivingHurtEvent event) {
        if (event.getEntity().hasEffect(ModContent.PROTECTION.get())
                && !event.getSource().is(DamageTypes.FELL_OUT_OF_WORLD) && !event.getSource().is(DamageTypes.GENERIC_KILL)) {
            event.setAmount(event.getAmount() * 0.2F);
        }
    }
}
