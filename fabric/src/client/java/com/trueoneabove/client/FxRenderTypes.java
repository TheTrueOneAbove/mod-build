package com.trueoneabove.client;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * The effects' render types. Glows are additive and write no depth; cores are solid black; everything is
 * double-sided.
 */
public final class FxRenderTypes {
    private FxRenderTypes() {}

    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, path); }

    /** Depth-tested, but writes no depth (26.2 depth is reversed: nearer is greater). */
    private static final DepthStencilState TEST_NO_WRITE = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false);

    private static RenderPipeline colour(String name, BlendFunction blend, boolean writeDepth) {
        RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.MATRICES_PROJECTION)
                .withLocation(id("pipeline/" + name))
                .withVertexShader("core/position_color")
                .withFragmentShader("core/position_color")
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withCull(false)
                .withDepthStencilState(writeDepth ? DepthStencilState.DEFAULT : TEST_NO_WRITE);
        if (blend != null) b.withColorTargetState(new ColorTargetState(blend));
        return RenderPipelines.register(b.build());
    }

    private static RenderPipeline textured(String name, BlendFunction blend) {
        RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.MATRICES_PROJECTION)
                .withLocation(id("pipeline/" + name))
                .withVertexShader("core/position_tex_color")
                .withFragmentShader("core/position_tex_color")
                .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.SAMPLER0)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withCull(false)
                // no blend: alpha-cut (the shader discards clear texels) and depth-writing
                .withDepthStencilState(blend == null ? DepthStencilState.DEFAULT : TEST_NO_WRITE);
        if (blend != null) b.withColorTargetState(new ColorTargetState(blend));
        return RenderPipelines.register(b.build());
    }

    private static final RenderPipeline GLOW_PIPE = colour("glow", BlendFunction.LIGHTNING, false);
    private static final RenderPipeline CORE_PIPE = colour("core", null, true);
    private static final RenderPipeline VOID_PIPE = colour("void", BlendFunction.TRANSLUCENT, true);
    private static final RenderPipeline ADD_PIPE = textured("additive", BlendFunction.LIGHTNING);
    private static final RenderPipeline SMOKE_PIPE = textured("smoke", BlendFunction.TRANSLUCENT);
    private static final RenderPipeline CUTOUT_PIPE = textured("cutout", null);

    private static RenderType plain(String name, RenderPipeline p) {
        return RenderType.create(TrueOneAboveMod.MODID + "_" + name, RenderSetup.builder(p).createRenderSetup());
    }

    private static RenderType tex(String name, RenderPipeline p, Identifier texture) {
        return RenderType.create(TrueOneAboveMod.MODID + "_" + name,
                RenderSetup.builder(p).withTexture("Sampler0", texture).createRenderSetup());
    }

    /** Additive glow: position + colour only. */
    public static final RenderType GLOW = plain("glow", GLOW_PIPE);

    /** Solid black core that occludes what is behind it. */
    public static final RenderType CORE = plain("core", CORE_PIPE);

    // ---------------------------------------------------------------- the Gate of Babylon (one sprite sheet)

    public static final Identifier GATE_TEX = id("textures/fx/gate.png");

    /** Weapons: textured, alpha-cut, full-bright, double-sided, and unfogged so far swords never fade out. */
    public static final RenderType GATE_BLADE = tex("gate_blade", CUTOUT_PIPE, GATE_TEX);

    /** Gates, glows, trails, flares, sparks: textured and additive. */
    public static final RenderType GATE_ADD = tex("gate_add", ADD_PIPE, GATE_TEX);

    public static final Identifier GW_SWORDS_TEX = id("textures/fx/gw_swords.png");

    /** God Wand's sword sprites as the Gate's weapons: textured, alpha-cut. */
    public static final RenderType GW_BLADE = tex("gw_blade", CUTOUT_PIPE, GW_SWORDS_TEX);

    /** The glow round those swords (their light-sword sprites): additive. */
    public static final RenderType GW_SWORD_ADD = tex("gw_sword_add", ADD_PIPE, GW_SWORDS_TEX);

    public static final Identifier GW_TEX = id("textures/fx/gw_vfx.png");

    /** God Wand's effect atlas (smoke puffs, lightning, streak beams): textured and additive. */
    public static final RenderType GW_ADD = tex("gw_add", ADD_PIPE, GW_TEX);

    public static final Identifier BLACKHOLE_TEX = id("textures/fx/blackhole.png");

    /** The ray-traced black hole sprites ({@link BlackHoleSprites}): textured and additive. */
    public static final RenderType BLACKHOLE = tex("blackhole", ADD_PIPE, BLACKHOLE_TEX);

    /** Dust and smoke: textured and translucent. */
    public static final RenderType GATE_SMOKE = tex("gate_smoke", SMOKE_PIPE, GATE_TEX);

    /** Translucent, depth-writing surface used for the domain's void sky. */
    public static final RenderType VOID = plain("void", VOID_PIPE);

    private static final RenderPipeline SKY_ALPHA_PIPE = colour("sky_alpha", BlendFunction.TRANSLUCENT, false);

    /** JayRSky's sky: translucent colour, no depth. */
    public static final RenderType SKY_ALPHA = plain("sky_alpha", SKY_ALPHA_PIPE);

    /** The JayRSky emblem on the sky. */
    public static final RenderType JAYRSKY_EMBLEM = tex("jayrsky_emblem", SMOKE_PIPE, id("textures/environment/jayrsky_circle.png"));

    /** Loads the class (the pipelines register with the game before its shaders are compiled). */
    public static void init() {}
}
