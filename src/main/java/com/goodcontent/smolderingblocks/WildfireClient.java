package com.goodcontent.smolderingblocks;

import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Client-only linkage: dedicated servers never resolve renderer/texture classes. */
@Mod.EventBusSubscriber(modid = BetterContentFire.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WildfireClient {
    private WildfireClient() {}

    @SubscribeEvent public static void registerPack(AddPackFindersEvent event) {
        GeneratedAssets.registerPack(event); // Legacy IDs remain renderable in existing saves.
    }

    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        GeneratedAssets.registerRenderLayers(event);
    }

    @SubscribeEvent public static void models(ModelEvent.ModifyBakingResult event) {
        CharredModel.clearWarnings();
        var models = event.getModels();
        models.replaceAll((id, model) -> id instanceof ModelResourceLocation
                && id.getNamespace().equals(BetterContentFire.ID) && id.getPath().equals("source_remnant")
                ? new CharredModel(model, models) : model);
    }
}
