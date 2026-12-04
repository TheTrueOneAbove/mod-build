package com.trueoneabove.client;

import com.trueoneabove.TOAConfig;
import com.trueoneabove.WonderlandOptimizer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * The client half of the wonderland.jar optimizations: Wonderland mobs past {@code wonderlandRenderDistance}
 * aren't drawn at all. With ten times the spawns that's a lot of models (and their fancy renderers) saved,
 * which matters most on phones. Entities being spaghettified are always drawn. (Asked by the entity-render mixin.)
 */
public final class WonderlandRenderCull {
    private WonderlandRenderCull() {}

    private static double limit2 = 96.0 * 96.0;
    private static int lastRefresh = -1000;

    public static boolean hide(Entity e) {
        if (ClientState.tick - lastRefresh > 20 || ClientState.tick < lastRefresh) {
            lastRefresh = ClientState.tick;
            int d = TOAConfig.WONDERLAND_RENDER_DISTANCE.get();
            limit2 = d <= 0 ? -1.0 : (double) d * d;
        }
        if (limit2 < 0 || !WonderlandOptimizer.isWonderland(e.getType())) return false;
        var cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
        return e.distanceToSqr(cam) > limit2 && !ClientState.SPAG.containsKey(e.getId());
    }
}
