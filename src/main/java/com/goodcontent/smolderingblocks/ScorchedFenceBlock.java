package com.goodcontent.smolderingblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public final class ScorchedFenceBlock extends FenceBlock {
    private final boolean smoldering;
    public ScorchedFenceBlock(boolean smoldering, BlockBehaviour.Properties properties) {
        super(properties); this.smoldering = smoldering;
    }
    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (smoldering) FireEvents.advance(level, pos, FireBlocks.Shape.FENCE, random);
    }
    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (smoldering) FireEvents.smoke(level, pos, random);
    }
}
