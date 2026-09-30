package com.bettercontent.betterwildfire;

import com.bettercontent.betterwildfire.gametest.FireGameTests;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(BetterContentFire.ID)
public final class BetterContentFire {
    public static final String ID = "better_wildfire";

    public BetterContentFire() {
        var modBus = FMLJavaModLoadingContext.get().getModEventBus();
        FireBlocks.BLOCKS.register(modBus);
        FireBlocks.ITEMS.register(modBus);
        FireBlocks.BLOCK_ENTITIES.register(modBus);
        modBus.addListener(this::registerTests);
        modBus.addListener(GeneratedAssets::registerPack);
        modBus.addListener(GeneratedAssets::registerRenderLayers);
        MinecraftForge.EVENT_BUS.register(FireEvents.class);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, FireConfig.SPEC);
    }

    private void registerTests(RegisterGameTestsEvent event) {
        event.register(FireGameTests.class);
    }
}
