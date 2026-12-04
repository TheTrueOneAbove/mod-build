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

    // ---------------------------------------------------------------- the Gate of Babylon (one sprite sheet)

    public static final net.minecraft.resources.ResourceLocation GATE_TEX =
            new net.minecraft.resources.ResourceLocation(com.trueoneabove.TrueOneAboveMod.MODID, "textures/fx/gate.png");

    /** Weapons: textured, alpha-cut, lit like entities, depth-writing so they sort properly against each other. */
    public static final RenderType GATE_BLADE = create("trueoneabove_gate_blade",
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 262144, true, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                    .setTextureState(new TextureStateShard(GATE_TEX, true, false))
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(true));

    private static final ShaderStateShard POS_COL_TEX = new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionColorTexShader);

    /** Gates, glows, trails, flares, sparks: textured and additive. */
    public static final RenderType GATE_ADD = create("trueoneabove_gate_add",
            DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS, 262144, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(POS_COL_TEX)
                    .setTextureState(new TextureStateShard(GATE_TEX, true, false))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    public static final net.minecraft.resources.ResourceLocation GW_SWORDS_TEX =
            new net.minecraft.resources.ResourceLocation(com.trueoneabove.TrueOneAboveMod.MODID, "textures/fx/gw_swords.png");

    /** God Wand's sword sprites as the Gate's weapons: textured, alpha-cut, full-bright. */
    public static final RenderType GW_BLADE = create("trueoneabove_gw_blade",
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 65536, true, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                    .setTextureState(new TextureStateShard(GW_SWORDS_TEX, true, false))
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(true));

    /** The glow round those swords (their light-sword sprites): additive. */
    public static final RenderType GW_SWORD_ADD = create("trueoneabove_gw_sword_add",
            DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS, 65536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(POS_COL_TEX)
                    .setTextureState(new TextureStateShard(GW_SWORDS_TEX, true, false))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    public static final net.minecraft.resources.ResourceLocation GW_TEX =
            new net.minecraft.resources.ResourceLocation(com.trueoneabove.TrueOneAboveMod.MODID, "textures/fx/gw_vfx.png");

    /** God Wand's effect atlas (smoke puffs, lightning, streak beams): textured and additive. */
    public static final RenderType GW_ADD = create("trueoneabove_gw_add",
            DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS, 65536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(POS_COL_TEX)
                    .setTextureState(new TextureStateShard(GW_TEX, true, false))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    public static final net.minecraft.resources.ResourceLocation BLACKHOLE_TEX =
            new net.minecraft.resources.ResourceLocation(com.trueoneabove.TrueOneAboveMod.MODID, "textures/fx/blackhole.png");

    /** The ray-traced black hole sprites ({@link BlackHoleSprites}): textured and additive. */
    public static final RenderType BLACKHOLE = create("trueoneabove_blackhole",
            DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS, 4096, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(POS_COL_TEX)
                    .setTextureState(new TextureStateShard(BLACKHOLE_TEX, true, false))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    /** Dust and smoke: textured and translucent. */
    public static final RenderType GATE_SMOKE = create("trueoneabove_gate_smoke",
            DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS, 131072, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(POS_COL_TEX)
                    .setTextureState(new TextureStateShard(GATE_TEX, true, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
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
