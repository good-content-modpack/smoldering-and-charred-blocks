package com.goodcontent.smolderingblocks.mixin;

import com.goodcontent.smolderingblocks.FireEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractArrow.class)
public abstract class AcceptedArrowHitMixin {
    // Forge skips native block hit handling when impact is cancelled or stopped without damage.
    @Inject(method = "onHitBlock", at = @At("TAIL"))
    private void smoldering$acceptedBlockHit(BlockHitResult hit, CallbackInfo ci) {
        var arrow = (AbstractArrow)(Object)this;
        if (arrow.level() instanceof ServerLevel level && arrow.isOnFire() && !arrow.isRemoved())
            FireEvents.tryIgnite(level, hit.getBlockPos());
    }
}
