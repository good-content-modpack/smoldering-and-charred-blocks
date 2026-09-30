package com.bettercontent.betterwildfire;

import net.minecraftforge.common.ForgeConfigSpec;

public final class FireConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.DoubleValue SPREAD_CHANCE;
    public static final ForgeConfigSpec.IntValue SMOLDER_TICKS;
    public static final ForgeConfigSpec.IntValue MAX_IGNITIONS_PER_TICK;
    public static final ForgeConfigSpec.IntValue PLAYER_RADIUS;
    public static final ForgeConfigSpec.DoubleValue RECOVERY_CHANCE;

    static {
        var builder = new ForgeConfigSpec.Builder();
        builder.push("wildfire");
        SPREAD_CHANCE = builder.comment("Chance for each eligible neighbor to start smoldering per spread attempt")
                .defineInRange("spreadChance", 0.05, 0, 1);
        SMOLDER_TICKS = builder.defineInRange("smolderTicks", 80, 20, 1200);
        MAX_IGNITIONS_PER_TICK = builder.defineInRange("maxIgnitionsPerTick", 64, 1, 1024);
        PLAYER_RADIUS = builder.defineInRange("playerRadius", 128, 16, 256);
        RECOVERY_CHANCE = builder.defineInRange("groundRecoveryChance", 0.03, 0, 1);
        builder.pop();
        SPEC = builder.build();
    }

    private FireConfig() {}
}
