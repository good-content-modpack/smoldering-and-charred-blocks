package com.bettercontent.betterwildfire.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BaseFireBlock.class)
public abstract class BaseFireBlockPresentationMixin {
    @Inject(method = "animateTick", at = @At("HEAD"), cancellable = true)
    private void betterWildfire$hideNormalFireEffects(BlockState state, Level level,
            BlockPos pos, RandomSource random, CallbackInfo ci) {
        // Soul fire, campfires and burning entity overlays are deliberately untouched.
        if (state.is(Blocks.FIRE)) ci.cancel();
    }
}
