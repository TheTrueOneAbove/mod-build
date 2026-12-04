package com.trueoneabove.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.trueoneabove.Packets;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;

/** The client half of one ability: what the server's effects packets mean, and how to draw them. */
public abstract class Part {
    public void fx(Packets.AbilityFx m) {}

    public void tick(Minecraft mc) {}

    /** Additive light and other effects, drawn into the shared effects buffers (flushed by the caller). */
    public void render(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) {}

    /** Real blocks in flight; return true if anything was drawn (the caller then flushes). */
    public boolean renderBlocks(PoseStack ps, MultiBufferSource.BufferSource buf, Camera cam, float pt) { return false; }

    /** Anything to tick or draw. */
    public boolean active() { return false; }

    public void clear() {}
}
