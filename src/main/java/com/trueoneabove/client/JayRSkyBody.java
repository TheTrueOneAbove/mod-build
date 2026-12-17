package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.lang.reflect.Method;

/**
 * JayRSky's player body on the Illusioner skeleton. Each player part rides the bind-to-posed matrix of the matching
 * Illusioner joint, so every clip plays unchanged. Used by IllusionerSkinMixin for both the normal draw and the
 * mirror/shatter path (which takes triangles instead of vertices).
 */
public final class JayRSkyBody {
    // joint indices from illusioner.skm bind-pose bounds; part names from vanilla's player layer
    private static final int[] JOINTS = {15, 7, 11, 8, 2, 4};
    private static final String[] PARTS = {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg"};
    // each part's attach pivot (x, y) in mesh space: player pivots mapped by (-px/16, 1.5 - py/16); body unused
    private static final float[] PIVOTS = {0, 1.5f, 0, 0, 0.3125f, 1.375f, -0.3125f, 1.375f, 0.11875f, 0.75f, -0.11875f, 0.75f};
    private static ModelPart[] parts;
    private static Method sinkTriangle;

    private JayRSkyBody() {}

    public static ModelPart part(int i) {
        if (parts == null) {
            ModelPart root = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER);
            ModelPart[] p = new ModelPart[6];
            for (int k = 0; k < 6; k++) p[k] = root.getChild(PARTS[k]);
            parts = p;
        }
        return parts[i];
    }

    // stand punches: their Mob never ticks swingTime, so the vanilla animate packet's `swinging` flag is caught here instead
    private static final java.util.Map<net.minecraft.world.entity.Entity, float[]> JABS = new java.util.WeakHashMap<>();
    private static float[] jab; // the boss being drawn right now: start time of its right and left jab
    private static float now;

    /** Called for every entity about to render; remembers the Flarial being drawn and any swing it just got. */
    public static void track(net.minecraft.world.entity.Entity e, float partial) {
        if (!(e instanceof net.minecraft.world.entity.LivingEntity l) || !e.getClass().getName().endsWith("IllusionerEntity")) {
            jab = null;
            return;
        }
        now = e.level().getGameTime() + partial;
        jab = JABS.computeIfAbsent(e, k -> new float[] {-99, -99});
        if (l.swinging) {
            jab[l.swingingArm == net.minecraft.world.InteractionHand.OFF_HAND ? 1 : 0] = (float) e.level().getGameTime();
            l.swinging = false;
        }
    }

    /** 0..1 how far part i (2 right arm, 3 left arm) is thrust out right now. */
    public static float punch(int i) {
        if (jab == null || (i != 2 && i != 3)) return 0;
        float t = (now - jab[i - 2]) / 5f;
        return t <= 0 || t >= 1 ? 0 : net.minecraft.util.Mth.sin(t * (float) Math.PI);
    }

    // render-thread scratch: place() runs six times per boss per frame, so it allocates nothing
    private static final Matrix4f JOINT = new Matrix4f(), BODY = new Matrix4f();
    private static final Matrix3f NORMAL = new Matrix3f();
    private static final Vector3f WANT = new Vector3f(), GOT = new Vector3f();

    private static Matrix4f joint(float[] m, int o, Matrix4f dst) { // their row-major 3x4 -> JOML column-major
        return dst.set(m[o], m[o + 4], m[o + 8], 0, m[o + 1], m[o + 5], m[o + 9], 0,
                m[o + 2], m[o + 6], m[o + 10], 0, m[o + 3], m[o + 7], m[o + 11], 1);
    }

    /** Moves pose from mesh space into part i's pixel space; mats == null gives the unscaled rest pose (bind). */
    public static void place(PoseStack pose, float[] mats, int i) {
        if (mats != null) {
            pose.scale(1.25f, 1.25f, 1.25f); // their renderer scales 1.5: 1.5 x 1.25 = 2x a player
            Matrix4f joint = joint(mats, JOINTS[i] * 12, JOINT);
            if (i != 1) {
                // their rig lets limbs drift (the robe hides it); keep the limb's rotation, pin its pivot where the body puts it
                float px = PIVOTS[i * 2], py = PIVOTS[i * 2 + 1];
                Vector3f want = joint(mats, 7 * 12, BODY).transformPosition(px, py, 0, WANT);
                Vector3f got = joint.transformDirection(px, py, 0, GOT);
                joint.setTranslation(want.sub(got));
            }
            pose.last().pose().mul(joint);
            pose.last().normal().mul(NORMAL.set(joint));
        }
        pose.translate(0, 1.5f, 0); // player model pixels -> mesh space, as vanilla's entity renderer does
        pose.scale(-1f, -1f, 1f);
    }

    /** Feeds the posed player body to their SkinnedModel.TriangleSink; bind points are clamped into their mesh bounds. */
    public static void triangles(float[] mats, Object sink, float[] bounds) throws ReflectiveOperationException {
        if (sinkTriangle == null) {
            sinkTriangle = Class.forName("com.fqkeh.illusioner.client.render.skinned.SkinnedModel$TriangleSink")
                    .getMethod("triangle", int.class, float[].class, float[].class, float[].class, float[].class);
        }
        Capture rest = new Capture(), posed = new Capture();
        PoseStack pose = new PoseStack();
        for (int i = 0; i < 6; i++) {
            pose.pushPose(); place(pose, null, i); part(i).render(pose, rest, 0, 0); pose.popPose();
            pose.pushPose(); place(pose, mats, i); part(i).render(pose, posed, 0, 0); pose.popPose();
        }
        float[] p = new float[9], n = new float[9], uv = new float[6], bind = new float[9];
        int t = 0;
        for (int q = 0; q + 3 < posed.count && q + 3 < rest.count; q += 4) {
            for (int[] tri : QUAD) {
                for (int c = 0; c < 3; c++) {
                    int v = q + tri[c];
                    System.arraycopy(posed.data, v * 8, p, c * 3, 3);
                    System.arraycopy(posed.data, v * 8 + 5, n, c * 3, 3);
                    uv[c * 2] = posed.data[v * 8 + 3];
                    uv[c * 2 + 1] = posed.data[v * 8 + 4];
                    for (int k = 0; k < 3; k++)
                        bind[c * 3 + k] = Math.max(bounds[k], Math.min(bounds[k + 3], rest.data[v * 8 + k]));
                }
                sinkTriangle.invoke(sink, t++, p, n, uv, bind);
            }
        }
    }

    private static final int[][] QUAD = {{0, 1, 2}, {0, 2, 3}};

    /** Records what ModelPart emits: x y z u v nx ny nz per vertex. */
    private static final class Capture implements VertexConsumer {
        float[] data = new float[8 * 256];
        int count;

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v,
                           int overlay, int light, float nx, float ny, float nz) {
            if ((count + 1) * 8 > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
            float[] d = data;
            int o = count++ * 8;
            d[o] = x; d[o + 1] = y; d[o + 2] = z; d[o + 3] = u; d[o + 4] = v; d[o + 5] = nx; d[o + 6] = ny; d[o + 7] = nz;
        }

        @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() {}
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
    }
}
