package com.trueoneabove;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A secondary optimization layer for wonderland.jar (server side).
 * Entity activation range: a Wonderland mob farther than {@code wonderlandActiveRange} from every player only
 * ticks every 4th tick (staggered by entity id, so the work is spread evenly). That's most of the AI and
 * pathfinding cost of a crowded Wonderland, which the 10x spawns make a lot more crowded.
 * Left alone: bosses (big health pools), anything ridden or riding, anything hurt in the last second, anything
 * leashed or on fire, and everything while a freeze is running.
 */
public final class WonderlandOptimizer {
    /** EntityType -> belongs to wonderland.jar; asked every tick for every mob, so cached. */
    private static final Map<EntityType<?>, Boolean> IS_WONDER = new ConcurrentHashMap<>();

    public static boolean isWonderland(EntityType<?> type) {
        return IS_WONDER.computeIfAbsent(type, t -> {
            ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(t);
            return id != null && id.getNamespace().equals(Wonderland.NAMESPACE);
        });
    }

    private static boolean enabled = true;
    private static double range = 40.0D;

    /** Refreshes the cached config values (called once a second, not per entity). */
    public static void refresh() {
        try {
            enabled = TOAServerConfig.WONDERLAND_OPTIMIZE.get();
            range = TOAServerConfig.WONDERLAND_ACTIVE_RANGE.get();
        } catch (RuntimeException ignored) {
            // config not loaded yet
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (!enabled) return;
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide || !(e instanceof Mob mob)) return;
        // 3 of every 4 ticks may be skipped; the 4th always runs
        if (((e.tickCount + e.getId()) & 3) == 0) return;
        if (!isWonderland(e.getType())) return;
        long t = System.nanoTime();
        if (!(e.getMaxHealth() >= 150.0F || e.isVehicle() || e.isPassenger() || mob.isLeashed()
                || e.hurtTime > 0 || e.isOnFire() || e.tickCount < 40
                || e.level().hasNearbyAlivePlayer(e.getX(), e.getY(), e.getZ(), Load.stressed() ? Math.max(16.0D, range * 0.6D) : range))) {
            event.setCanceled(true);
        }
        Perf.SERVER.add(Perf.S_WONDER_AI, t);
    }
}
