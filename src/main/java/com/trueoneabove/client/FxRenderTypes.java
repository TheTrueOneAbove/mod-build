package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/**
 * Cheap custom render types. Vanilla's lightning/translucent types sort every quad each frame and are
 * back-face culled (forcing double the vertices); these are unsorted, double-sided and write no depth.
 */
public final class FxRenderTypes extends RenderType {
    private FxRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int size,
                          boolean affectsCrumbling, boolean sort, Runnable setup, Runnable clear) {
        super(name, format, mode, size, affectsCrumbling, sort, setup, clear);
        throw new IllegalStateException("not instantiable");
    }

    /** Additive glow: position + colour only. */
    public static final RenderType GLOW = create("trueoneabove_glow",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 65536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    /** Solid black core that occludes what is behind it. */
    public static final RenderType CORE = create("trueoneabove_core",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 65536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /** Translucent, depth-writing surface used for the domain's void sky. */
    public static final RenderType VOID = create("trueoneabove_void",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 262144, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));
}
