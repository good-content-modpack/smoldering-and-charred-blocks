package com.goodcontent.smolderingblocks.diagnostics;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;

/** One process-local budget; never retains world/player/menu references. */
@Mod.EventBusSubscriber(modid = "smoldering_blocks")
public final class RuntimeDiagnostics {
    public static final PlaytestLog LOG = new PlaytestLog("smoldering_blocks");
    private RuntimeDiagnostics() {}
    public static void initialize() {
        var mods = net.minecraftforge.fml.ModList.get();
        var own = mods.getModFileById("smoldering_blocks");
        String source = LOG.sourceIdentity(own == null ? null : own.getFile().findResource("META-INF", "better-content-source.properties"));
        String version = mods.getModContainerById("smoldering_blocks").map(c -> c.getModInfo().getVersion().toString()).orElse("UNKNOWN");
        LOG.status("common", version, source, () -> PlaytestLog.fields("enabled", true, "dynamictrees", mods.isLoaded("dynamictrees"), "dynamic_tree_policy", "native_defer"));
    }
    public static void event(String category, String event, String result, String reason) {
        if (!LOG.enabled(category)) return;
        LOG.event(category, event, "server", result, reason, () -> "");
    }
    public static PlaytestLog.Context context(net.minecraft.world.level.Level level) {
        return new PlaytestLog.Context(level.isClientSide ? "client" : "server", level.dimension().location().toString(), level.getGameTime(), "", "");
    }
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) { FeatureObservation.tick(LOG); LOG.summary("server"); }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { FeatureObservation.stopped(LOG); LOG.reset("server"); }
}
