package ru.dfcraft;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client-only accessibility options; contains no client game classes. */
public final class ClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue GREY_ENABLED;
    public static final ForgeConfigSpec.DoubleValue GREY_INTENSITY;
    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("accessibility");
        GREY_ENABLED = builder.comment("Enable the Grey World colour filter.").define("greyWorldFilter", true);
        GREY_INTENSITY = builder.comment("Filter intensity from 0 to 1.").defineInRange("greyWorldIntensity", 1.0, 0.0, 1.0);
        builder.pop();
        SPEC = builder.build();
    }
    private ClientConfig() { }
}
