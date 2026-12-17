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
    public static final ForgeConfigSpec.BooleanValue JAYRSKY_BOSS;
    public static final ForgeConfigSpec.BooleanValue ALT_BOSS;
    public static final ForgeConfigSpec.BooleanValue JOJO_SKIN;
    public static final ForgeConfigSpec.IntValue WONDERLAND_RENDER_DISTANCE;
    public static final ForgeConfigSpec.BooleanValue DH_TUNING;
    public static final ForgeConfigSpec.IntValue DH_PHONE_THREADS;
    public static final ForgeConfigSpec.DoubleValue DH_PHONE_CPU;
    public static final ForgeConfigSpec.BooleanValue DH_WONDERLAND_GENERATION;
    public static final ForgeConfigSpec.BooleanValue DH_YIELD;
    public static final ForgeConfigSpec.BooleanValue NO_PAUSE_SAVE_ON_TRAVEL;
    public static final ForgeConfigSpec.BooleanValue GATE_CAMERA;
    public static final ForgeConfigSpec.BooleanValue GATE_FILM;
    public static final ForgeConfigSpec.BooleanValue GATE_MUSIC, GATE_MUSIC_OTHERS;
    public static final ForgeConfigSpec.DoubleValue GATE_MUSIC_VOLUME;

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
        JAYRSKY_BOSS = b.comment("Point at a player and press the Flarial boss key to start the Flarial boss fight there (needs The Illusioner mod).")
                .define("jayrskyBoss", false);
        ALT_BOSS = b.comment("Holding Alt starts the Flarial boss on the player you point at, instead of opening the Gate.")
                .define("altStartsBoss", false);
        JOJO_SKIN = b.comment("The boss looks like JoJo bean instead of Flarial.")
                .define("jojoBeanSkin", false);
        WONDERLAND_RENDER_DISTANCE = b.comment("Wonderland (wonderland.jar) mobs farther than this many blocks aren't drawn.",
                        "0 = off. Defaults to 48 on phones, 96 elsewhere.")
                .defineInRange("wonderlandRenderDistance", isMobile() ? 48 : 96, 0, 512);
        b.push("distantHorizons");
        DH_TUNING = b.comment("Tune Distant Horizons (if installed) through its API. Off = never touch DH.",
                        "Nothing is written to DH's own config: switching this off gives every DH setting back.")
                .define("enabled", true);
        DH_PHONE_THREADS = b.comment("On phones: how many worker threads DH may use (0 = DH decides).",
                        "DH picks 4 on an 8-core phone, which starves the built-in server and the render thread.")
                .defineInRange("phoneThreads", 2, 0, 16);
        DH_PHONE_CPU = b.comment("On phones: share of time each DH thread may run (1.0 = DH decides).")
                .defineInRange("phoneThreadRunTime", 0.6D, 0.05D, 1.0D);
        DH_WONDERLAND_GENERATION = b.comment("Let DH generate new distant terrain in wonderland.jar's dimensions.",
                        "Off: LODs already made still draw, but no new ones are generated while you're in Wonderland.")
                .define("generateInWonderland", false);
        DH_YIELD = b.comment("While a universe cut, black hole or the Will is changing thousands of blocks, DH's threads",
                        "back off to 15% so the game doesn't stall (DH would rebuild every touched chunk at once).")
                .define("backOffDuringHeavyEdits", true);
        b.pop();
        b.push("gateOfBabylon");
        GATE_CAMERA = b.comment("Direct the camera like a film while your Gate of Babylon is open (letterbox, eleven shots, HUD hidden).")
                .define("cinematicCamera", true);
        GATE_FILM = b.comment("Film look while your Gate is open: bloom, golden lens streaks, colour grade, vignette, grain.",
                        "Heavy on the graphics card; turn off if it stutters.")
                .define("filmGrade", true);
        GATE_MUSIC = b.comment("Play the Gate's music (MONTAGEM POLYCHROME, super slowed; the sound event trueoneabove:gate_music, which a",
                        "resource pack can replace) from the cast until the last sword has burned away.")
                .define("music", true);
        GATE_MUSIC_OTHERS = b.comment("Also play it when someone else's Gate opens near you (not only your own).")
                .define("musicForOthersGates", true);
        GATE_MUSIC_VOLUME = b.comment("Its volume (also scaled by the Jukebox/Note Blocks slider).")
                .defineInRange("musicVolume", 0.85D, 0.0D, 1.0D);
        b.pop();
        NO_PAUSE_SAVE_ON_TRAVEL = b.comment("Singleplayer: don't pause (and save all ~50 dimensions) every time you change dimension.",
                        "Vanilla 1.20.1 does that for the split second the loading screen shows; autosave still runs as normal.")
                .define("noSaveOnDimensionChange", true);
        SPEC = b.build();
    }

    private TOAConfig() {}
}
