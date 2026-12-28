package com.goodcontent.smolderingblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A damaged, inert remnant. Only source geometry survives, never source gameplay callbacks. */
public final class RemnantBlock extends BaseEntityBlock implements SimpleWaterloggedBlock {
    public static final BooleanProperty SMOLDERING = BooleanProperty.create("smoldering");

    public RemnantBlock() {
        super(Properties.of().strength(0.7f).noOcclusion().dynamicShape().noLootTable()
                .lightLevel(state -> state.getValue(SMOLDERING) ? 3 : 0)
                .isRedstoneConductor((state, world, pos) -> false)
                .isSuffocating((state, world, pos) -> false)
                .isViewBlocking((state, world, pos) -> false));
        registerDefaultState(stateDefinition.any().setValue(SMOLDERING, false)
                .setValue(BlockStateProperties.WATERLOGGED, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SMOLDERING, BlockStateProperties.WATERLOGGED);
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RemnantMemory(pos, state);
    }

    private static RemnantMemory memory(BlockGetter world, BlockPos pos) {
        // Shape queries can run from another mod's ChunkEvent.Load/Unload callback while
        // the chunk is still being promoted or saved. A ServerLevel block-entity lookup
        // requests the chunk again and can deadlock the server during world shutdown.
        BlockEntity entity;
        if (world instanceof ServerLevel level) {
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            entity = chunk == null ? null : chunk.getBlockEntity(pos);
        } else {
            entity = world.getBlockEntity(pos);
        }
        return entity instanceof RemnantMemory memory ? memory : null;
    }

    public static BlockState source(BlockGetter world, BlockPos pos) {
        var memory = memory(world, pos);
        return memory == null ? Blocks.AIR.defaultBlockState() : memory.source();
    }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        var memory = memory(world, pos);
        if (memory == null) return Shapes.empty(); // unloaded chunk or client tag not yet present
        BlockState source = memory.source();
        return source.isAir() ? (memory.needsRecovery() ? Shapes.block() : Shapes.empty()) : source.getShape(world, pos, context);
    }

    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        BlockState source = source(world, pos);
        return source.isAir() ? Shapes.empty() : source.getCollisionShape(world, pos, context);
    }

    @Override public VoxelShape getBlockSupportShape(BlockState state, BlockGetter world, BlockPos pos) {
        BlockState source = source(world, pos);
        return source.isAir() ? Shapes.empty() : source.getBlockSupportShape(world, pos);
    }

    @Override public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        return Shapes.empty();
    }

    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        return state.getFluidState().isEmpty();
    }

    @Override public FluidState getFluidState(BlockState state) {
        return state.getValue(BlockStateProperties.WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
            LevelAccessor world, BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(BlockStateProperties.WATERLOGGED)) {
            world.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(world));
        }
        return state;
    }

    @Override public void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        if (!state.getValue(SMOLDERING)) return;
        RemnantMemory current = memory(world, pos);
        int remaining = current == null ? 0 : current.smolderTicksRemaining(world.getGameTime());
        if (remaining > 0) {
            // An earlier block instance's scheduled callback may still own this position.
            world.scheduleTick(pos, this, remaining);
            return;
        }
        finishSmoldering(world, pos, state);
    }

    static boolean finishSmoldering(ServerLevel world, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof RemnantBlock) || !state.getValue(SMOLDERING) || world.getBlockState(pos) != state) return false;
        RemnantMemory current = memory(world, pos);
        if (!world.setBlock(pos, state.setValue(SMOLDERING, false), Block.UPDATE_ALL)) return false;
        if (current != null && memory(world, pos) == current) {
            current.clearSmolderDeadline();
            world.sendBlockUpdated(pos, state, world.getBlockState(pos), Block.UPDATE_CLIENTS);
        }
        return true;
    }

    // Smoldering can sustain vanilla spread, but the consumption hook protects the remnant itself.
    @Override public int getFlammability(BlockState state, BlockGetter world, BlockPos pos, Direction face) {
        return state.getValue(SMOLDERING) ? 5 : 0;
    }

    @Override public int getFireSpreadSpeed(BlockState state, BlockGetter world, BlockPos pos, Direction face) {
        return state.getValue(SMOLDERING) ? 30 : 0;
    }

    @Override public void animateTick(BlockState state, Level world, BlockPos pos, RandomSource random) {
        if (!state.getValue(SMOLDERING)) return;
        if (random.nextInt(8) == 0) {
            world.addParticle(ParticleTypes.SMOKE, pos.getX() + random.nextDouble(),
                    pos.getY() + 0.7, pos.getZ() + random.nextDouble(), 0, 0.015, 0);
        }
        if (random.nextInt(24) == 0) {
            world.addParticle(ParticleTypes.SMALL_FLAME, pos.getX() + random.nextDouble(),
                    pos.getY() + 0.6, pos.getZ() + random.nextDouble(), 0, 0.005, 0);
        }
    }
}
