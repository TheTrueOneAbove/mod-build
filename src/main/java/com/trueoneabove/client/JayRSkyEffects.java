package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** JayRSky's look: no vanilla clouds or sun; the sky is drawn by {@link JayRSkyRenderer}. */
public class JayRSkyEffects extends DimensionSpecialEffects {
    public JayRSkyEffects() {
        super(Float.NaN, true, SkyType.NORMAL, false, false);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) { return fogColor; }

    @Override
    public boolean isFoggyAt(int x, int y) { return false; }

    @Override
    public float[] getSunriseColor(float timeOfDay, float partialTicks) { return null; }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, Camera camera,
                             Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
        JayRSkyRenderer.render(poseStack, projectionMatrix, ticks + partialTick);
        return true;
    }
}
