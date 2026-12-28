package com.goodcontent.smolderingblocks.mixin;

import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

/** Render shape only: collision, support, fire damage and spread remain native. */
@Mixin(FireBlock.class)
public abstract class FireBlockRenderMixin extends BaseFireBlock {
    protected FireBlockRenderMixin(BlockBehaviour.Properties properties) {
        super(properties, 1.0F);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return state.is(Blocks.FIRE) ? RenderShape.INVISIBLE : super.getRenderShape(state);
    }
}
