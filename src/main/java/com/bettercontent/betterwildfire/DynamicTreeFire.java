package com.bettercontent.betterwildfire;

import com.ferreusveritas.dynamictrees.block.branch.BranchBlock;
import com.ferreusveritas.dynamictrees.entity.FallingTreeEntity;
import com.ferreusveritas.dynamictrees.util.BranchDestructionData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Loaded only when Dynamic Trees is present. Native FIRE felling keeps the collapse visible. */
public final class DynamicTreeFire {
    public static boolean tryFell(ServerLevel level, BlockPos pos, BlockState source) {
        if (!(source.getBlock() instanceof BranchBlock branch)) return false;
        BranchDestructionData data = branch.destroyBranchFromNode(level, pos, Direction.DOWN, true, null);
        if (data == null || data.species == null || data.woodVolume == null) return false;
        return FallingTreeEntity.dropTree(level, data,
                data.species.getBranchesDrops(level, data.woodVolume), FallingTreeEntity.DestroyType.FIRE) != null;
    }

    private DynamicTreeFire() {}
}
