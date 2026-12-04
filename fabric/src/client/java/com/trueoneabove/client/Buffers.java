package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.rendertype.RenderType;

/** Where the effects write their geometry: one vertex consumer per render type (what Buffers was). */
public interface Buffers {
    VertexConsumer getBuffer(RenderType type);

    /** Hands everything written so far to the renderer. */
    default void endBatch() {}
}
