package com.trueoneabove.client;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.renderer.rendertype.RenderType;

/** Immediate quad drawing inside the sky pass (26.2 has no tesselator): build, upload, draw. */
final class SkyDraw {
    private SkyDraw() {}

    private static ByteBufferBuilder bytes;

    static BufferBuilder begin(RenderType type) {
        if (bytes == null) bytes = new ByteBufferBuilder(1 << 18);
        return new BufferBuilder(bytes, PrimitiveTopology.QUADS, type.format());
    }

    /** A vertex buffer that lives on the GPU until closed. */
    record Static(GpuBuffer buffer, int vertices) implements AutoCloseable {
        @Override public void close() { buffer.close(); }
    }

    static Static upload(BufferBuilder bb) {
        try (MeshData mesh = bb.build()) {
            if (mesh == null) return null;
            GpuBuffer buf = RenderSystem.getDevice().createBuffer(() -> "TheTrueOneAbove sky", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
            return new Static(buf, mesh.drawState().vertexCount());
        }
    }

    static void draw(RenderType type, Static s) {
        if (s == null || s.vertices() < 4) return;
        int indices = s.vertices() / 4 * 6;
        RenderSystem.AutoStorageIndexBuffer quads = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        type.prepare().drawFromBuffer(s.buffer(), quads.getBuffer(indices), quads.type(), 0, 0, indices);
    }

    static void end(RenderType type, BufferBuilder bb) {
        try (Static s = upload(bb)) {
            draw(type, s);
        } catch (RuntimeException e) {
            // a failed upload costs one frame of sky, nothing more
        }
    }
}
