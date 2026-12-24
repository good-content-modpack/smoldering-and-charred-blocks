package com.goodcontent.smolderingblocks;

import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.tree.species.Species;
import com.ferreusveritas.dynamictrees.block.rooty.RootyBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.fml.ModList;

/** Isolated visual fixture; invoked only when Dynamic Trees is loaded. */
public final class DynamicTreeVisualScene {
    public static void grow(ServerLevel level, BlockPos root) {
        if (!ModList.get().isLoaded("dynamictrees")) return;
        Species species = Species.REGISTRY.getAll().stream()
                .filter(candidate -> candidate.getRegistryName() != null &&
                        candidate.getRegistryName().getPath().equals("oak"))
                .findFirst().orElseThrow();
        for (BlockPos clear : BlockPos.betweenClosed(root.offset(-5, 1, -5), root.offset(5, 25, 5))) {
            level.setBlock(clear, Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(root.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(root, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        level.setBlock(root.above(), species.getSapling().orElseThrow().defaultBlockState(), 3);
        if (!species.transitionToTree(level, root.above()) || !TreeHelper.isBranch(level.getBlockState(root.above()))) {
            throw new IllegalStateException("Visual Dynamic Tree did not generate");
        }
        if (level.getBlockState(root).getBlock() instanceof RootyBlock rooty) {
            for (int attempt = 0; attempt < 100; attempt++) {
                rooty.fertilize(level, root, 2);
                rooty.updateTree(level.getBlockState(root), level, root, level.random, true);
            }
        }
    }

    public static void burn(ServerLevel level, BlockPos root) {
        BlockPos trunk = root.above();
        if (!TreeHelper.isBranch(level.getBlockState(trunk)) || FireEvents.tryIgnite(level, trunk)) {
            throw new IllegalStateException("Expected an intact branch deferred to Dynamic Trees");
        }
        // Stage vanilla fire consumption. Dynamic Trees owns the branch removal and fall.
        var area = new net.minecraft.world.phys.AABB(trunk).inflate(16);
        var falling = com.ferreusveritas.dynamictrees.entity.FallingTreeEntity.class;
        int before = level.getEntitiesOfClass(falling, area).size();
        level.setBlock(trunk, Blocks.FIRE.defaultBlockState(), 3);
        if (TreeHelper.isBranch(level.getBlockState(trunk)) || level.getEntitiesOfClass(falling, area).size() <= before) {
            throw new IllegalStateException("Visual Dynamic Tree did not fall");
        }
    }

    private DynamicTreeVisualScene() {}
}
