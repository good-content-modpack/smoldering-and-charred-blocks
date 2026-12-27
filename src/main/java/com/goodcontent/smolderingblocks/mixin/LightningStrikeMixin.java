package com.goodcontent.smolderingblocks.mixin;

import com.goodcontent.smolderingblocks.FireEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightningBolt.class)
public abstract class LightningStrikeMixin {
    @Shadow private boolean visualOnly;
    @Unique private boolean smoldering$observedStrike;

    @Inject(method = "tick", at = @At("HEAD"))
    private void smoldering$admittedStrike(CallbackInfo ci) {
        var bolt = (LightningBolt)(Object)this;
        if (smoldering$observedStrike || !(bolt.level() instanceof ServerLevel level)
                || bolt.isRemoved() || level.getEntity(bolt.getId()) != bolt) return;
        smoldering$observedStrike = true;
        if (!visualOnly) FireEvents.lightningStrike(level, bolt.blockPosition());
    }
}
