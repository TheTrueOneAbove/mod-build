package com.trueoneabove;

import net.minecraftforge.common.ForgeConfigSpec;

/** World/server settings (saved to trueoneabove-common.toml). */
public final class TOAServerConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.ConfigValue<String> WONDERLAND_DIM;
    public static final ForgeConfigSpec.BooleanValue WONDERLAND_OPTIMIZE;
    public static final ForgeConfigSpec.IntValue WONDERLAND_ACTIVE_RANGE;
    public static final ForgeConfigSpec.BooleanValue GATE_CRATER;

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
        GATE_CRATER = b.comment("The Gate of Babylon's last sword blasts a crater into the ground where it strikes.")
                .define("gateCrater", true);
        SPEC = b.build();
    }

    private TOAServerConfig() {}
}
