package com.goodcontent.smolderingblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public final class ScorchedSlabBlock extends SlabBlock {
    private final boolean smoldering;
    public ScorchedSlabBlock(boolean smoldering, BlockBehaviour.Properties properties) {
        super(properties);
        this.smoldering = smoldering;
    }
    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (smoldering) FireEvents.advance(level, pos, FireBlocks.Shape.SLAB, random);
    }
    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (smoldering) FireEvents.smoke(level, pos, random);
    }
}
