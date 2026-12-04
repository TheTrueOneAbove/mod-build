package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The world effects' own vertex buffers, one per render type, drawn in this order: solid black cores, the void sky,
 * weapons, smoke, then everything additive.
 *
 * Why: Minecraft's shared buffer source keeps a single buffer for every render type that isn't one of its own.
 * Asking it for a second type ends the first, so an effect that wrote its black core and its glow interleaved
 * had the core drawn as glow (black glow is invisible). That's why the black holes had no black centre.
 */
public final class FxBuffers {
    private FxBuffers() {}

    private static MultiBufferSource.BufferSource source;

    public static MultiBufferSource.BufferSource get() {
        if (source == null) {
            Map<RenderType, BufferBuilder> fixed = new LinkedHashMap<>();
            for (RenderType t : new RenderType[]{FxRenderTypes.CORE, FxRenderTypes.VOID, FxRenderTypes.GATE_BLADE,
                    FxRenderTypes.GATE_SMOKE, FxRenderTypes.GLOW, FxRenderTypes.GATE_ADD, FxRenderTypes.GW_ADD, FxRenderTypes.GW_BLADE, FxRenderTypes.GW_SWORD_ADD, FxRenderTypes.BLACKHOLE}) {
                fixed.put(t, new BufferBuilder(t.bufferSize()));
            }
            source = MultiBufferSource.immediateWithBuffers(fixed, new BufferBuilder(2048));
        }
        return source;
    }
}
