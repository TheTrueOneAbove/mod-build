package com.trueoneabove;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.clock.WorldClock;

/**
 * JayRSky stays at noon and YuyoUru at dusk. Each dimension has its own world clock (data/trueoneabove/world_clock),
 * which is set to that time and paused when the server starts.
 */
public final class FixedClocks {
    private FixedClocks() {}

    private static void hold(MinecraftServer server, String name, long time) {
        var key = ResourceKey.create(Registries.WORLD_CLOCK, Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, name));
        server.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).get(key).ifPresent(clock -> {
            server.clockManager().setTotalTicks(clock, time);
            server.clockManager().setPaused(clock, true);
        });
    }

    public static void apply(MinecraftServer server) {
        hold(server, "jayrsky", 6000L);
        hold(server, "yuyouru", 12600L);
    }
}
