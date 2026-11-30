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
    public static final ForgeConfigSpec.IntValue QUALITY;
    public static final ForgeConfigSpec.BooleanValue MENU_BLUR;
    public static final ForgeConfigSpec.ConfigValue<String> DESTINATION;
    public static final ForgeConfigSpec.BooleanValue RIFT_TO_JAYRSKY;
    public static final ForgeConfigSpec.IntValue WONDERLAND_RENDER_DISTANCE;

    /** Phones and other ARM devices default to Medium effects. */
    private static boolean isMobile() {
        String arch = System.getProperty("os.arch", "").toLowerCase(java.util.Locale.ROOT);
        return arch.contains("aarch64") || arch.startsWith("arm") || new java.io.File("/system/build.prop").exists();
    }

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
                .defineInRange("particleDensity", isMobile() ? 0.75D : 1.0D, 0.0D, 1.0D);
        QUALITY = b.comment("Effects quality: 0 = Low, 1 = Medium, 2 = High. Defaults to Medium on phones/ARM, High elsewhere.")
                .defineInRange("effectsQuality", isMobile() ? 1 : 2, 0, 2);
        MENU_BLUR = b.comment("Real background blur behind the Alt menu (frosted glass). Off by default on phones/ARM.")
                .define("menuBlur", !isMobile());
        DESTINATION = b.comment("Dimension the reality break sends you to, e.g. the_wonderland:winter_wonderland. Empty = automatic.")
                .define("wonderlandDestination", "");
        RIFT_TO_JAYRSKY = b.comment("Make the reality break lead to JayRSky (overrides wonderlandDestination).")
                .define("riftToJayRSky", false);
        WONDERLAND_RENDER_DISTANCE = b.comment("Wonderland (wonderland.jar) mobs farther than this many blocks aren't drawn.",
                        "0 = off. Defaults to 48 on phones, 96 elsewhere.")
                .defineInRange("wonderlandRenderDistance", isMobile() ? 48 : 96, 0, 512);
        SPEC = b.build();
    }

    private TOAConfig() {}
}
