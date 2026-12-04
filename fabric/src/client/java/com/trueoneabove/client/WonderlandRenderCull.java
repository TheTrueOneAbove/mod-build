package com.trueoneabove.client;

import com.trueoneabove.TOAConfig;
import com.trueoneabove.TrueOneAboveMod;
import com.trueoneabove.WonderlandOptimizer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The client half of the wonderland.jar optimizations: Wonderland mobs past {@code wonderlandRenderDistance}
 * aren't drawn at all. With ten times the spawns that's a lot of models (and their fancy renderers) saved,
 * which matters most on phones. Entities being spaghettified are always drawn.
 */
@Mod.EventBusSubscriber(modid = TrueOneAboveMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WonderlandRenderCull {
    private WonderlandRenderCull() {}

    private static double limit2 = 96.0 * 96.0;
    private static int lastRefresh = -1000;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRender(RenderLivingEvent.Pre<?, ?> event) {
        if (ClientState.tick - lastRefresh > 20 || ClientState.tick < lastRefresh) {
            lastRefresh = ClientState.tick;
            int d = TOAConfig.WONDERLAND_RENDER_DISTANCE.get();
            limit2 = d <= 0 ? -1.0 : (double) d * d;
        }
        if (limit2 < 0) return;
        LivingEntity e = event.getEntity();
        if (!WonderlandOptimizer.isWonderland(e.getType())) return;
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (e.distanceToSqr(cam) > limit2 && !ClientState.SPAG.containsKey(e.getId())) event.setCanceled(true);
    }
}
