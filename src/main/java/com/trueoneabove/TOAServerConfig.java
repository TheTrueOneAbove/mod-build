package com.trueoneabove;

import net.minecraftforge.common.ForgeConfigSpec;

/** World/server settings (saved to trueoneabove-common.toml). */
public final class TOAServerConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.ConfigValue<String> WONDERLAND_DIM;
    public static final ForgeConfigSpec.BooleanValue WONDERLAND_OPTIMIZE;
    public static final ForgeConfigSpec.IntValue WONDERLAND_ACTIVE_RANGE;
    public static final ForgeConfigSpec.BooleanValue GATE_CRATER;
    public static final ForgeConfigSpec.BooleanValue GATE_RIFT;
    public static final ForgeConfigSpec.IntValue GATE_WAIT;
    public static final ForgeConfigSpec.BooleanValue GATE_WAIT_FOREVER;
    public static final ForgeConfigSpec.ConfigValue<String> CRATER_SYNC;
    public static final ForgeConfigSpec.BooleanValue ADAPTIVE_LOAD;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        WONDERLAND_DIM = b.comment(
                        "Dimension that reality-break victims are sent to, e.g. 'the_wonderland:some_dimension'.",
                        "Leave empty to pick a random dimension from the wonderland.jar mod automatically.",
                        "Run /trueoneabove dimensions in game to list what is available.")
                .define("wonderlandDimension", "");
        WONDERLAND_OPTIMIZE = b.comment(
                        "Optimize wonderland.jar: its mobs that are far from every player only tick every 4th tick",
                        "(like Paper's entity activation range). Bosses, ridden mobs and anything just hurt tick normally.")
                .define("wonderlandOptimizations", true);
        WONDERLAND_ACTIVE_RANGE = b.comment("Distance (blocks) from the nearest player within which Wonderland mobs tick every tick.")
                .defineInRange("wonderlandActiveRange", 40, 16, 128);
        GATE_CRATER = b.comment("The Gate of Babylon changes the ground: the giant swords blast craters, scorch the ground and",
                        "fling blocks, and the rain of swords leaves small pits. Off: the ground is never touched.")
                .define("gateCrater", true);
        GATE_RIFT = b.comment("The last sword of the Gate of Babylon also tears a deep rift across the ground (needs gateCrater).")
                .define("gateRift", true);
        GATE_WAIT = b.comment("Ticks the Gate of Babylon waits, swords loaded, for its caster to right-click (or press Alt) and unleash",
                        "them before it fires on its own. 0: it fires straight away.")
                .defineInRange("gateWaitTicks", 139, 0, 1200);
        GATE_WAIT_FOREVER = b.comment("The Gate of Babylon waits, swords loaded, for as long as its caster likes, until they right-click",
                        "(or press Alt). Off: it uses gateWaitTicks instead.")
                .define("gateWaitForever", true);
        CRATER_SYNC = b.comment("How the Gate's craters reach the players watching them. 'sections' (default): small block-change",
                        "packets, one per 16x16x16 section, which other mods' threads (Sound Physics, Entity Culling) can read safely",
                        "while they apply. 'chunks': whole chunks are re-sent (the old way: faster to apply, but it rewrites a chunk the",
                        "client already has while those threads read it, which they log as 'Missing Palette entry' errors).")
                .define("craterSync", "sections");
        ADAPTIVE_LOAD = b.comment("When the server is falling behind (average tick close to 50 ms), the mod's bulk work gives way: the",
                        "Wonderland spawn multiplier pauses, craters and cuts shrink their per-tick block budget, and far-away",
                        "Wonderland mobs are put to sleep from closer in. It lets go again once the server has caught up.")
                .define("adaptiveLoad", true);
        SPEC = b.build();
    }

    private TOAServerConfig() {}
}
