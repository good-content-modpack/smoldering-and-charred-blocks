package com.bettercontent.betterwildfire;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WoodType;

public final class ScorchedFenceGateBlock extends FenceGateBlock {
    private final boolean smoldering;
    public ScorchedFenceGateBlock(boolean smoldering, BlockBehaviour.Properties properties) {
        super(properties, WoodType.OAK); this.smoldering = smoldering;
    }
    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (smoldering) FireEvents.advance(level, pos, FireBlocks.Shape.FENCE_GATE, random);
    }
    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (smoldering) FireEvents.smoke(level, pos, random);
    }
}
