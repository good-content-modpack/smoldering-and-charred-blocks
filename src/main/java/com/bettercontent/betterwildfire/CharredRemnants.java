package com.bettercontent.betterwildfire;

import com.bettercontent.betterwildfire.diagnostics.FeatureObservation;
import com.bettercontent.betterwildfire.diagnostics.RuntimeDiagnostics;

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

    public static boolean tryChar(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            FeatureObservation.record(RuntimeDiagnostics.LOG, FeatureObservation.Outcome.DEFERRED_UNLOADED); return false;
        }
        BlockState source = level.getBlockState(pos);
        if (!supports(source, level, pos)) {
            FeatureObservation.record(RuntimeDiagnostics.LOG, FeatureObservation.Outcome.REJECTED_SOURCE); return false;
        }
        BlockState target = FireBlocks.REMNANT.get().defaultBlockState()
                .setValue(RemnantBlock.SMOLDERING, true)
                .setValue(BlockStateProperties.WATERLOGGED,
                        source.hasProperty(BlockStateProperties.WATERLOGGED)
                                && source.getValue(BlockStateProperties.WATERLOGGED));
        // No destroyBlock, onCaughtFire, source loot or source block entity transfer.
        // Store before notifying neighbours so collision/support queries see the original geometry.
        if (!level.setBlock(pos, target, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
            FeatureObservation.record(RuntimeDiagnostics.LOG, FeatureObservation.Outcome.REJECTED_WRITE); return false;
        }
        if (!(level.getBlockEntity(pos) instanceof RemnantMemory memory)) {
            FeatureObservation.record(RuntimeDiagnostics.LOG, FeatureObservation.Outcome.ABORTED_MEMORY);
            throw new IllegalStateException("Charred remnant is missing its source memory at " + pos);
        }
        memory.setSource(source);
        level.sendBlockUpdated(pos, target, target, Block.UPDATE_CLIENTS);
        level.updateNeighborsAt(pos, target.getBlock());
        level.scheduleTick(pos, target.getBlock(), FireConfig.SMOLDER_TICKS.get());
        FeatureObservation.record(RuntimeDiagnostics.LOG, FeatureObservation.Outcome.COMMITTED);
        return true;
    }
}
