package com.goodcontent.smolderingblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public final class GroundBlock extends BaseEntityBlock {
    private final boolean smoldering;
    public GroundBlock(boolean smoldering, BlockBehaviour.Properties properties) {
        super(properties);
        this.smoldering = smoldering;
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new GroundMemory(pos, state); }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        if (smoldering && !oldState.is(this) && level instanceof ServerLevel server)
            server.scheduleTick(pos, this, FireConfig.SMOLDER_TICKS.get());
    }
    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (smoldering) FireEvents.advance(level, pos, FireBlocks.Shape.GROUND, random);
    }
    @Override public boolean isRandomlyTicking(BlockState state) { return !smoldering; }
    @Override public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!smoldering) FireEvents.recoverGround(level, pos, random);
    }
    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (smoldering) FireEvents.smoke(level, pos, random);
    }
    @Override public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return smoldering ? 35 : 0;
    }
    @Override public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return smoldering ? 30 : 0;
    }
}
