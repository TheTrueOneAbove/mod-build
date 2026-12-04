package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Stands in for 1.20's BlockDraw.renderSingleBlock: 26.2 draws blocks by submitting their model parts to
 * the frame's collector. The buffer argument is kept so the callers read as before; it's not used.
 */
public final class BlockDraw {
    private static final BlockDraw INSTANCE = new BlockDraw();
    private static final BlockDisplayContext CONTEXT = BlockDisplayContext.create();
    private BlockModelResolver resolver;
    private final BlockModelRenderState model = new BlockModelRenderState();

    private BlockDraw() {}

    public static BlockDraw get() { return INSTANCE; }

    public void renderSingleBlock(BlockState state, PoseStack ps, Buffers buf, int light, int overlay) {
        var collector = FxBuffers.collector();
        if (collector == null || state.isAir()) return;
        if (resolver == null) resolver = new BlockModelResolver(Minecraft.getInstance().getModelManager());
        model.clear();
        resolver.update(model, state, CONTEXT);
        model.submit(ps, collector, light, overlay, 0);
    }
}
