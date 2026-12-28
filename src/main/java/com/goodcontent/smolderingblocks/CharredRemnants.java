package com.goodcontent.smolderingblocks;

import com.goodcontent.smolderingblocks.diagnostics.FeatureObservation;
import com.goodcontent.smolderingblocks.diagnostics.RuntimeDiagnostics;

import com.ferreusveritas.dynamictrees.block.branch.BranchBlock;
import com.ferreusveritas.dynamictrees.block.DynamicSaplingBlock;
import com.ferreusveritas.dynamictrees.block.FruitBlock;
import com.ferreusveritas.dynamictrees.block.PottedSaplingBlock;
import com.ferreusveritas.dynamictrees.block.leaves.DynamicLeavesBlock;
import com.ferreusveritas.dynamictrees.block.rooty.RootyBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import java.util.List;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

/** Admission and replacement shared by real fire, projectiles and asset discovery. */
public final class CharredRemnants {
    private static final TagKey<Block> PROTECTED = TagKey.create(Registries.BLOCK,
            new ResourceLocation(BetterContentFire.ID, "protected"));
    private static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK,
            new ResourceLocation(BetterContentFire.ID, "burnable_ground"));
    private static final TagKey<Block> PLANTS = TagKey.create(Registries.BLOCK,
            new ResourceLocation(BetterContentFire.ID, "burnable_plants"));

    private CharredRemnants() {}

    public static boolean isRemnant(BlockState state) {
        return state.getBlock() instanceof RemnantBlock || FireBlocks.isScorched(state.getBlock());
    }

    /** These must be left intact even if vanilla would attempt to consume them. */
    public static boolean isProtected(BlockState state) {
        return state.hasBlockEntity() || state.is(PROTECTED) || isRemnant(state);
    }

    public static boolean isDynamicTree(BlockState state) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return (id != null && id.getNamespace().startsWith("dynamictrees"))
                || (ModList.get().isLoaded("dynamictrees") && (state.getBlock() instanceof BranchBlock
                        || state.getBlock() instanceof DynamicLeavesBlock || state.getBlock() instanceof RootyBlock
                        || state.getBlock() instanceof DynamicSaplingBlock || state.getBlock() instanceof FruitBlock
                        || state.getBlock() instanceof PottedSaplingBlock));
    }

    public static boolean isExcluded(BlockState state) {
        return isProtected(state) || isDynamicTree(state);
    }

    private static boolean ordinaryShape(BlockState state, BlockGetter world, BlockPos pos) {
        Block block = state.getBlock();
        return block instanceof BushBlock || block instanceof LeavesBlock || block instanceof SlabBlock
                || block instanceof StairBlock || block instanceof FenceBlock || block instanceof FenceGateBlock
                || block instanceof DoorBlock || block instanceof TrapDoorBlock
                || state.isCollisionShapeFullBlock(world, pos);
    }

    private static boolean combustible(BlockState state, BlockGetter world, BlockPos pos) {
        // A waterlogged wooden slab/stair retains its combustible material even when
        // Forge reports zero in-state flammability because water occupies the shape.
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                && state.getValue(BlockStateProperties.WATERLOGGED)
                && (state.getBlock() instanceof SlabBlock || state.getBlock() instanceof StairBlock)) {
            return combustible(state.setValue(BlockStateProperties.WATERLOGGED, false), world, pos);
        }
        if (state.is(GROUND) || state.is(PLANTS) || state.getBlock() instanceof GrassBlock
                || ((state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock)
                        && state.ignitedByLava())) return true;
        for (Direction face : Direction.values()) {
            if (state.getFlammability(world, pos, face) > 0) return true;
        }
        return false;
    }

    public static boolean supports(BlockState state, BlockGetter world, BlockPos pos) {
        // TNT must retain its native fuse, not become an inert charred cube.
        return !isExcluded(state) && !(state.getBlock() instanceof TntBlock)
                && state.getRenderShape() == RenderShape.MODEL
                && ordinaryShape(state, world, pos) && combustible(state, world, pos);
    }

    /** Conservative context-free discovery for standard-model texture dependencies. */
    public static boolean maySupport(BlockState state) {
        if (isExcluded(state) || state.getBlock() instanceof TntBlock || state.getRenderShape() != RenderShape.MODEL) return false;
        // Client atlases can load before datapack tags. Discover ordinary foliage conservatively;
        // runtime admission still uses actual flammability/tags, not these discovery hints.
        if (state.getBlock() instanceof BushBlock || state.getBlock() instanceof GrassBlock) return true;
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (id != null && (id.getPath().contains("grass") || id.getPath().startsWith("overgrown_"))) return true;
        try {
            return supports(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException unsupportedContextDependentBlock) {
            // Context-dependent/custom blocks are not silently promoted to standard-model coverage.
            return false;
        }
    }

    /** Geometry-only admission for the extra pre-sync client sprite budget, never runtime permission. */
    static boolean mayHaveStandardModel(BlockState state) {
        if (isExcluded(state) || state.getBlock() instanceof TntBlock || state.getRenderShape() != RenderShape.MODEL) return false;
        try { return ordinaryShape(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO); }
        catch (RuntimeException unsupportedContextDependentBlock) { return false; }
    }

    public static boolean tryChar(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            FeatureObservation.record(RuntimeDiagnostics.LOG, FeatureObservation.Outcome.DEFERRED_UNLOADED); return false;
        }
        BlockState source = level.getBlockState(pos);
        if (!supports(source, level, pos)) {
            FeatureObservation.record(RuntimeDiagnostics.LOG, FeatureObservation.Outcome.REJECTED_SOURCE); return false;
        }
        var first = remnant(pos, source);
        List<Change> changes = List.of(first);
        if (source.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            var half = source.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF);
            BlockPos pair = half == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
            BlockState other = level.getBlockState(pair); // same loaded column
            if (!other.is(source.getBlock()) || other.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == half
                    || !supports(other, level, pair)) {
                FeatureObservation.record(RuntimeDiagnostics.LOG, FeatureObservation.Outcome.REJECTED_SOURCE); return false;
            }
            changes = half == DoubleBlockHalf.LOWER ? List.of(first, remnant(pair, other)) : List.of(remnant(pair, other), first);
        }
        int stage = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        int installed = 0;
        int smolderDuration = FireConfig.SMOLDER_TICKS.get();
        for (Change change : changes) {
            if (level.getBlockState(change.pos()) != change.source() || !level.setBlock(change.pos(), change.target(), stage)) {
                rollback(level, changes, installed, stage);
                FeatureObservation.record(RuntimeDiagnostics.LOG, FeatureObservation.Outcome.REJECTED_WRITE); return false;
            }
            installed++;
            if (!(level.getBlockEntity(change.pos()) instanceof RemnantMemory memory)) {
                rollback(level, changes, installed, stage);
                FeatureObservation.record(RuntimeDiagnostics.LOG, FeatureObservation.Outcome.ABORTED_MEMORY); return false;
            }
            memory.setSource(change.source());
            memory.startSmoldering(level.getGameTime(), smolderDuration);
        }
        // Both halves and memories are installed before notifying any neighbors.
        for (Change change : changes) {
            level.sendBlockUpdated(change.pos(), change.source(), change.target(), Block.UPDATE_CLIENTS);
            for (Direction direction : Direction.values()) {
                BlockPos neighbor = change.pos().relative(direction);
                if (!level.hasChunkAt(neighbor)) continue;
                level.neighborChanged(neighbor, change.source().getBlock(), change.pos());
                level.neighborShapeChanged(direction.getOpposite(), change.target(), neighbor, change.pos(), Block.UPDATE_CLIENTS, 512);
            }
            level.scheduleTick(change.pos(), change.target().getBlock(), smolderDuration);
        }
        FeatureObservation.record(RuntimeDiagnostics.LOG, FeatureObservation.Outcome.COMMITTED);
        return true;
    }

    private record Change(BlockPos pos, BlockState source, BlockState target) {}

    private static Change remnant(BlockPos pos, BlockState source) {
        return new Change(pos.immutable(), source, FireBlocks.REMNANT.get().defaultBlockState()
                .setValue(RemnantBlock.SMOLDERING, true)
                .setValue(BlockStateProperties.WATERLOGGED, source.hasProperty(BlockStateProperties.WATERLOGGED)
                                && source.getValue(BlockStateProperties.WATERLOGGED)));
    }

    private static void rollback(ServerLevel level, List<Change> changes, int installed, int flags) {
        for (int i = installed - 1; i >= 0; i--) {
            Change change = changes.get(i);
            if (level.getBlockState(change.pos()) == change.target()) level.setBlock(change.pos(), change.source(), flags);
        }
    }
}
