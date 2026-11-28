package com.trueoneabove;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client-side settings, editable in the Alt menu and saved to trueoneabove-client.toml. */
public final class TOAConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue CINEMATIC_CAMERA;
    public static final ForgeConfigSpec.BooleanValue SHOW_HALO;
    public static final ForgeConfigSpec.BooleanValue FLASH_EFFECTS;
    public static final ForgeConfigSpec.DoubleValue SHAKE;
    public static final ForgeConfigSpec.DoubleValue PARTICLES;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        CINEMATIC_CAMERA = b.comment("Switch to a front-facing camera during 'Let there be light'.")
                .define("cinematicCamera", true);
        SHOW_HALO = b.comment("Show the golden halo while ascending.")
                .define("showHalo", true);
        FLASH_EFFECTS = b.comment("Full-screen flashes and impact frames. Turn off if you are sensitive to flashing.")
                .define("flashEffects", true);
        SHAKE = b.comment("Camera shake strength (0 = off, 1 = full).")
                .defineInRange("screenShake", 1.0D, 0.0D, 1.0D);
        PARTICLES = b.comment("Particle density for the effects (0 = off, 1 = full).")
                .defineInRange("particleDensity", 1.0D, 0.0D, 1.0D);
        SPEC = b.build();
    }

    private TOAConfig() {}
}
