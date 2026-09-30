package com.bettercontent.betterwildfire;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class GroundMemory extends BlockEntity {
    private ResourceLocation recovery = new ResourceLocation("minecraft", "dirt");

    public GroundMemory(BlockPos pos, BlockState state) {
        super(FireBlocks.GROUND_MEMORY.get(), pos, state);
    }

    public ResourceLocation recovery() { return recovery; }

    public void setRecovery(ResourceLocation target) {
        recovery = target;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Recovery", recovery.toString());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        ResourceLocation parsed = ResourceLocation.tryParse(tag.getString("Recovery"));
        recovery = parsed == null ? new ResourceLocation("minecraft", "dirt") : parsed;
    }
}
