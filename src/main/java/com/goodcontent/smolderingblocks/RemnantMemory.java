package com.goodcontent.smolderingblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

/** Compact source-state memory, not the source inventory or functionality. No per-tick ticker. */
public final class RemnantMemory extends BlockEntity {
    public static final ModelProperty<BlockState> SOURCE = new ModelProperty<>();
    private volatile BlockState source = Blocks.AIR.defaultBlockState();

    public RemnantMemory(BlockPos pos, BlockState state) {
        super(FireBlocks.REMNANT_MEMORY.get(), pos, state);
    }

    public BlockState source() { return source; }

    public void setSource(BlockState source) {
        if (source.isAir() || source.hasBlockEntity() || CharredRemnants.isRemnant(source)) {
            throw new IllegalArgumentException("Invalid charred source: " + source);
        }
        this.source = source;
        setChanged();
        requestModelDataUpdate();
    }

    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Source", NbtUtils.writeBlockState(source));
    }

    @Override public void load(CompoundTag tag) {
        super.load(tag);
        BlockState decoded = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound("Source"));
        source = decoded.hasBlockEntity() || CharredRemnants.isRemnant(decoded)
                ? Blocks.AIR.defaultBlockState() : decoded;
    }

    @Override public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override public void handleUpdateTag(CompoundTag tag) {
        load(tag);
        refreshModel();
    }

    @Override public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet) {
        if (packet.getTag() != null) handleUpdateTag(packet.getTag());
    }

    private void refreshModel() {
        requestModelDataUpdate();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override public ModelData getModelData() {
        return ModelData.builder().with(SOURCE, source).build();
    }
}
