package com.goodcontent.smolderingblocks;

import com.goodcontent.smolderingblocks.gametest.FireGameTests;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(BetterContentFire.ID)
public final class BetterContentFire {
    public static final String ID = "smoldering_blocks";

    public BetterContentFire() {
        com.goodcontent.smolderingblocks.diagnostics.RuntimeDiagnostics.initialize();
        var modBus = FMLJavaModLoadingContext.get().getModEventBus();
        FireBlocks.BLOCKS.register(modBus);
        FireBlocks.ITEMS.register(modBus);
        FireBlocks.BLOCK_ENTITIES.register(modBus);
        modBus.addListener(this::registerTests);
        MinecraftForge.EVENT_BUS.register(FireEvents.class);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, FireConfig.SPEC);
    }

    private void registerTests(RegisterGameTestsEvent event) {
        event.register(FireGameTests.class);
    }
}
