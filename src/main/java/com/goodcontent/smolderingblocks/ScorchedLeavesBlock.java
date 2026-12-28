package com.goodcontent.smolderingblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

public final class ScorchedLeavesBlock extends LeavesBlock {
    private final boolean smoldering;
    public ScorchedLeavesBlock(boolean smoldering, BlockBehaviour.Properties properties) {
        super(properties);
        this.smoldering = smoldering;
    }
    @Override public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        // Apply vanilla distance semantics through the shape update itself. Do not
        // enqueue a leaf block tick: retained smoldering ticks are for burnout only.
        return distanceState(state, level, pos);
    }

    private static BlockState distanceState(BlockState state, LevelAccessor level, BlockPos pos) {
        int distance = 7;
        boolean unknown = false;
        for (Direction face : Direction.values()) {
            BlockPos neighbor = pos.relative(face);
            if (!level.hasChunkAt(neighbor)) { unknown = true; continue; }
            distance = Math.min(distance, 1 + LeavesBlock.getOptionalDistanceAt(level.getBlockState(neighbor)).orElse(7));
        }
        if (unknown) distance = Math.min(distance,state.getValue(DISTANCE));
        return state.setValue(DISTANCE,distance);
    }

    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        var updated = distanceState(state, level, pos);
        if (updated != state) level.setBlock(pos,updated,net.minecraft.world.level.block.Block.UPDATE_ALL);
        if (smoldering) FireEvents.advance(level, pos, FireBlocks.Shape.LEAVES, random);
    }
    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (smoldering) FireEvents.smoke(level, pos, random);
    }
}
