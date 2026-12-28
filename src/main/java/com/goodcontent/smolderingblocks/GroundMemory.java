package com.goodcontent.smolderingblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class GroundMemory extends BlockEntity {
    static final ResourceLocation DIRT = new ResourceLocation("minecraft", "dirt");
    private static final ResourceLocation BURNT = new ResourceLocation(BetterContentFire.ID, FireBlocks.Shape.GROUND.registryPath(false));
    private static final ResourceLocation SMOLDERING = new ResourceLocation(BetterContentFire.ID, FireBlocks.Shape.GROUND.registryPath(true));
    private ResourceLocation recovery = DIRT;

    static ResourceLocation safeRecovery(ResourceLocation target) {
        return target == null || target.getPath().isEmpty() || BURNT.equals(target) || SMOLDERING.equals(target) ? DIRT : target;
    }

    public GroundMemory(BlockPos pos, BlockState state) {
        super(FireBlocks.GROUND_MEMORY.get(), pos, state);
    }

    static ResourceLocation readRecovery(CompoundTag tag) {
        return safeRecovery(ResourceLocation.tryParse(tag.getString("Recovery")));
    }

    public ResourceLocation recovery() { return recovery; }

    public void setRecovery(ResourceLocation target) {
        recovery = safeRecovery(target);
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
        recovery = readRecovery(tag);
    }
}
