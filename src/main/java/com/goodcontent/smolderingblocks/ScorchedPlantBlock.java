package com.goodcontent.smolderingblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ScorchedPlantBlock extends BushBlock {
    private static final VoxelShape SHAPE = box(2, 0, 2, 14, 13, 14);
    private final boolean smoldering;
    public ScorchedPlantBlock(boolean smoldering, BlockBehaviour.Properties properties) {
        super(properties); this.smoldering = smoldering;
    }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (smoldering) FireEvents.advance(level, pos, FireBlocks.Shape.PLANT, random);
    }
    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (smoldering) FireEvents.smoke(level, pos, random);
    }
}
