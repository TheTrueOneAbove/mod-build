package com.trueoneabove;

import net.minecraftforge.common.ForgeConfigSpec;

/** World/server settings (saved to trueoneabove-common.toml). */
public final class TOAServerConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.ConfigValue<String> WONDERLAND_DIM;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        WONDERLAND_DIM = b.comment(
                        "Dimension that reality-break victims are sent to, e.g. 'the_wonderland:some_dimension'.",
                        "Leave empty to pick a random dimension from the wonderland.jar mod automatically.",
                        "Run /trueoneabove dimensions in game to list what is available.")
                .define("wonderlandDimension", "");
        SPEC = b.build();
    }

    private TOAServerConfig() {}
}
