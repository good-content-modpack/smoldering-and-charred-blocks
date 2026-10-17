package com.bettercontent.betterwildfire.mixin;

import com.bettercontent.betterwildfire.CharredRemnants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Changes only native fuel consumption, not the native fire tick/spread lottery. */
@Mixin(FireBlock.class)
public abstract class FireBlockConsumptionMixin {
    // Both tryCatchFire and onCaughtFire are Forge-added, stable-name methods.
    @Inject(method = "tryCatchFire", at = @At("HEAD"), cancellable = true, remap = false)
    private void betterWildfire$protectFuel(Level level, BlockPos pos, int chance,
            RandomSource random, int age, Direction face, CallbackInfo ci) {
        BlockState state = level.getBlockState(pos);
        // DT owns its own callbacks/consumption; never fell or preserve it here.
        if (CharredRemnants.isDynamicTree(state)) return;
        if (CharredRemnants.isProtected(state) || CharredRemnants.isRemnant(state)) ci.cancel();
    }

    @Inject(method = "tryCatchFire", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/state/BlockState;onCaughtFire(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/entity/LivingEntity;)V", remap = false),
            cancellable = true, remap = false)
    private void betterWildfire$charConsumedFuel(Level level, BlockPos pos, int chance,
            RandomSource random, int age, Direction face, CallbackInfo ci) {
        if (!(level instanceof ServerLevel server)) return;
        if (CharredRemnants.isDynamicTree(level.getBlockState(pos))) return;
        // The vanilla flammability roll already succeeded. Unsupported fuel keeps
        // its native callback (including TNT) and its native removal/fire result.
        if (CharredRemnants.tryChar(server, pos)) ci.cancel();
    }
}
