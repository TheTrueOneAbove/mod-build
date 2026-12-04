package com.trueoneabove.client.event;

import net.minecraft.client.Camera;

/** Camera angles and field of view for this frame, which the mod may change (fired from the Camera mixin). */
public final class ViewportEvent {
    private ViewportEvent() {}

    public static final class ComputeCameraAngles {
        private final Camera camera;
        private final double partialTick;
        private float yaw, pitch, roll;

        public ComputeCameraAngles(Camera camera, double partialTick, float yaw, float pitch, float roll) {
            this.camera = camera; this.partialTick = partialTick;
            this.yaw = yaw; this.pitch = pitch; this.roll = roll;
        }

        public Camera getCamera() { return camera; }
        public double getPartialTick() { return partialTick; }
        public float getYaw() { return yaw; }
        public float getPitch() { return pitch; }
        public float getRoll() { return roll; }
        public void setYaw(float v) { yaw = v; }
        public void setPitch(float v) { pitch = v; }
        public void setRoll(float v) { roll = v; }
    }

    public static final class ComputeFov {
        private final Camera camera;
        private final double partialTick;
        private double fov;

        public ComputeFov(Camera camera, double partialTick, double fov) {
            this.camera = camera; this.partialTick = partialTick; this.fov = fov;
        }

        public Camera getCamera() { return camera; }
        public double getPartialTick() { return partialTick; }
        public double getFOV() { return fov; }
        public void setFOV(double v) { fov = v; }
    }
}
