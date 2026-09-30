package com.bettercontent.betterwildfire;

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
        if (!FireEvents.tryIgnite(level, root.above())) {
            throw new IllegalStateException("Visual Dynamic Tree did not fall");
        }
    }

    private DynamicTreeVisualScene() {}
}
