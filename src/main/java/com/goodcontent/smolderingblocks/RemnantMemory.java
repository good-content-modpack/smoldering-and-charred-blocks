package com.goodcontent.smolderingblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

/** Compact source-state memory, not the source inventory or functionality. No per-tick ticker. */
public final class RemnantMemory extends BlockEntity {
    public static final ModelProperty<BlockState> SOURCE = new ModelProperty<>();
    private record Stored(BlockState state, Tag preserved, boolean unresolved) {}
    private volatile Stored stored = new Stored(Blocks.AIR.defaultBlockState(), null, false);
    private long smolderDeadline;

    public RemnantMemory(BlockPos pos, BlockState state) {
        super(FireBlocks.REMNANT_MEMORY.get(), pos, state);
    }

    public BlockState source() { return stored.state(); }
    public boolean needsRecovery() { return stored.unresolved(); }

    public void setSource(BlockState source) {
        if (source.isAir() || source.hasBlockEntity() || CharredRemnants.isRemnant(source)) {
            throw new IllegalArgumentException("Invalid charred source: " + source);
        }
        stored = new Stored(source, null, false);
        setChanged();
        requestModelDataUpdate();
    }

    void startSmoldering(long now, int duration) {
        smolderDeadline = SmolderDeadline.after(now, duration);
        setChanged();
    }

    int smolderTicksRemaining(long now) { return SmolderDeadline.remaining(smolderDeadline, now); }

    void clearSmolderDeadline() {
        smolderDeadline = 0;
        setChanged();
    }

    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        Stored value = stored;
        tag.put("Source", value.preserved() == null ? NbtUtils.writeBlockState(value.state()) : value.preserved().copy());
        SmolderDeadline.write(tag, smolderDeadline);
    }

    @Override public void load(CompoundTag tag) {
        super.load(tag);
        smolderDeadline = SmolderDeadline.read(tag);
        Tag raw = tag.get("Source");
        if (raw instanceof CompoundTag encoded && encoded.contains("Name", Tag.TAG_STRING)) {
            var id = ResourceLocation.tryParse(encoded.getString("Name"));
            if (id != null && BuiltInRegistries.BLOCK.getOptional(id).isPresent()) {
                BlockState decoded = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), encoded);
                if (!decoded.isAir() && !decoded.hasBlockEntity() && !CharredRemnants.isRemnant(decoded)
                        && NbtUtils.writeBlockState(decoded).equals(encoded)) {
                    stored = new Stored(decoded, null, false);
                    return;
                }
            }
        }
        // NbtUtils falls back to air for missing providers and can normalize invalid properties.
        // Keep the original payload so installing the exact provider again can restore it.
        stored = new Stored(Blocks.AIR.defaultBlockState(), raw == null ? null : raw.copy(), true);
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
        return ModelData.builder().with(SOURCE, source()).build();
    }
}
