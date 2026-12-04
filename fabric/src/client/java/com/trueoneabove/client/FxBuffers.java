package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The world effects' own vertex buffers, one per render type.
 *
 * The effects write vertices here while the level is being drawn; {@link #endBatch()} hands each render type's
 * vertices to the frame's {@link SubmitNodeCollector} as custom geometry, which draws them later in the frame.
 * Vertices are recorded already transformed, so they are replayed with no further transform.
 */
public final class FxBuffers implements Buffers {
    private static final FxBuffers INSTANCE = new FxBuffers();

    /** The collector of the frame being drawn; null outside level rendering. */
    private static @Nullable SubmitNodeCollector collector;

    private final Map<RenderType, Recorder> open = new LinkedHashMap<>();

    private FxBuffers() {}

    public static FxBuffers get() { return INSTANCE; }

    /** Called round the level render event: effects only draw while a collector is set. */
    /** Each endBatch() draws after the previous one, as it did with 1.20's immediate buffers. */
    private static int batchOrder;

    public static void begin(SubmitNodeCollector c) { collector = c; batchOrder = 1; }

    /** The frame's collector, for blocks and text (null outside the level pass). */
    public static @Nullable SubmitNodeCollector collector() { return collector; }

    public static void end() {
        INSTANCE.endBatch();
        collector = null;
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        return open.computeIfAbsent(type, t -> new Recorder());
    }

    @Override
    public void endBatch() {
        if (open.isEmpty()) return;
        SubmitNodeCollector c = collector;
        if (c != null) {
            PoseStack identity = new PoseStack();
            var ordered = c.order(batchOrder++);
            for (Map.Entry<RenderType, Recorder> e : open.entrySet()) {
                Recorder r = e.getValue();
                if (r.count == 0) continue;
                Recorder snapshot = r.snapshot();
                ordered.submitCustomGeometry(identity, e.getKey(), (pose, vc) -> snapshot.replay(vc));
            }
        }
        open.clear();
    }

    /** Records vertices (every attribute; the target format takes what it uses). */
    static final class Recorder implements VertexConsumer {
        private static final int STRIDE = 12; // x y z color u v overlay light nx ny nz flags
        float[] f = new float[STRIDE * 64];
        int count;
        private int base = -STRIDE;

        Recorder snapshot() {
            Recorder r = new Recorder();
            r.f = Arrays.copyOf(f, count * STRIDE);
            r.count = count;
            return r;
        }

        void replay(VertexConsumer vc) {
            for (int i = 0, o = 0; i < count; i++, o += STRIDE) {
                vc.addVertex(f[o], f[o + 1], f[o + 2]);
                int flags = Float.floatToRawIntBits(f[o + 11]);
                if ((flags & 1) != 0) vc.setColor(Float.floatToRawIntBits(f[o + 3]));
                if ((flags & 2) != 0) vc.setUv(f[o + 4], f[o + 5]);
                if ((flags & 4) != 0) vc.setOverlay(Float.floatToRawIntBits(f[o + 6]));
                if ((flags & 8) != 0) vc.setLight(Float.floatToRawIntBits(f[o + 7]));
                if ((flags & 16) != 0) vc.setNormal(f[o + 8], f[o + 9], f[o + 10]);
            }
        }

        private void flag(int bit) {
            f[base + 11] = Float.intBitsToFloat(Float.floatToRawIntBits(f[base + 11]) | bit);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if ((count + 1) * STRIDE > f.length) f = Arrays.copyOf(f, f.length * 2);
            base = count * STRIDE;
            count++;
            f[base] = x; f[base + 1] = y; f[base + 2] = z;
            f[base + 11] = Float.intBitsToFloat(0);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return setColor((a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255));
        }

        @Override
        public VertexConsumer setColor(int argb) {
            f[base + 3] = Float.intBitsToFloat(argb); flag(1);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            f[base + 4] = u; f[base + 5] = v; flag(2);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            f[base + 6] = Float.intBitsToFloat((u & 65535) | (v & 65535) << 16); flag(4);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            f[base + 7] = Float.intBitsToFloat((u & 65535) | (v & 65535) << 16); flag(8);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            f[base + 8] = x; f[base + 9] = y; f[base + 10] = z; flag(16);
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) { return this; }
    }
}
