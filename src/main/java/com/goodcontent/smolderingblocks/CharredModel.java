package com.goodcontent.smolderingblocks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

/** Reuses the original baked geometry/variants; only sprite UVs and living tint are replaced. */
public final class CharredModel implements BakedModel {
    private static final ModelProperty<Vec3> OFFSET = new ModelProperty<>();
    private static final ModelProperty<Long> SEED = new ModelProperty<>();
    private static final ModelProperty<ModelData> SOURCE_DATA = new ModelProperty<>();
    private static final Set<ResourceLocation> MISSING = ConcurrentHashMap.newKeySet();

    static void clearWarnings() { MISSING.clear(); }
    private final BakedModel fallback;
    private final Map<ResourceLocation, BakedModel> models;
    // One cache per baked model generation, keyed by canonical source state.
    private final Map<BlockState, java.util.Optional<BakedModel>> sourceModels = new ConcurrentHashMap<>();

    public CharredModel(BakedModel fallback, Map<ResourceLocation, BakedModel> models) {
        this.fallback = fallback;
        this.models = models;
    }

    private BakedModel sourceModel(BlockState source) {
        if (source == null || source.isAir() || CharredRemnants.isRemnant(source)) return null;
        return sourceModels.computeIfAbsent(source, state -> {
            BakedModel model = models.get(BlockModelShaper.stateToModelLocation(state));
            // isCustomRenderer controls item/BEWLR presentation, not ordinary terrain quads.
            return model instanceof CharredModel ? java.util.Optional.empty() : java.util.Optional.ofNullable(model);
        }).orElse(null);
    }

    @Override public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData data) {
        BlockState source = data.get(RemnantMemory.SOURCE);
        if (source == null && world.getBlockEntity(pos) instanceof RemnantMemory memory) source = memory.source();
        BakedModel original = sourceModel(source);
        if (original == null) return data;
        ModelData sourceData = original.getModelData(world, pos, source, ModelData.EMPTY);
        return data.derive().with(RemnantMemory.SOURCE, source).with(SOURCE_DATA, sourceData)
                .with(OFFSET, source.getOffset(world, pos)).with(SEED, source.getSeed(pos)).build();
    }

    private static ModelData sourceData(ModelData data) {
        ModelData source = data.get(SOURCE_DATA);
        return source == null ? ModelData.EMPTY : source;
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        return List.of(); // Never show a generic oak/poppy fallback while source data is pending.
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
            ModelData data, RenderType renderType) {
        BlockState source = data.get(RemnantMemory.SOURCE);
        BakedModel original = sourceModel(source);
        if (original == null || state == null) return List.of();
        Long seed = data.get(SEED);
        RandomSource selection = CharredModelGeometry.sourceRandom(seed, random);
        List<BakedQuad> quads = original.getQuads(source, side, selection, sourceData(data), renderType);
        if (quads.isEmpty()) return quads;
        boolean smoldering = state.getValue(RemnantBlock.SMOLDERING);
        Vec3 offset = data.get(OFFSET);
        if (offset == null) offset = Vec3.ZERO;
        List<BakedQuad> result = new ArrayList<>(quads.size());
        for (BakedQuad quad : quads) {
            int[] sourceVertices = quad.getVertices();
            if (!CharredModelGeometry.isBlockQuad(sourceVertices)) continue;
            TextureAtlasSprite oldSprite = quad.getSprite();
            TextureAtlasSprite sprite = sprite(oldSprite, smoldering);
            int[] vertices = CharredModelGeometry.remap(sourceVertices,
                    oldSprite.getU0(), oldSprite.getU1(), oldSprite.getV0(), oldSprite.getV1(),
                    sprite.getU0(), sprite.getU1(), sprite.getV0(), sprite.getV1(),
                    offset.x, offset.y, offset.z, sprite == oldSprite ? 0xff3a3a3a : -1);
            result.add(new BakedQuad(vertices, -1, quad.getDirection(), sprite, quad.isShade(), quad.hasAmbientOcclusion()));
        }
        return result;
    }

    private static TextureAtlasSprite sprite(TextureAtlasSprite source, boolean smoldering) {
        ResourceLocation id = CharredSpriteSource.spriteId(source.contents().name(), smoldering);
        TextureAtlasSprite generated = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(id);
        if (!generated.contents().name().equals(id)) {
            if (MISSING.add(id)) LogUtils.getLogger().warn(
                    "Unsupported charred sprite {}: retaining source geometry/texture with dark vertex fallback", id);
            return source;
        }
        return generated;
    }

    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        BlockState source = data.get(RemnantMemory.SOURCE);
        BakedModel model = sourceModel(source);
        return model == null ? ChunkRenderTypeSet.of(RenderType.cutoutMipped())
                : model.getRenderTypes(source, CharredModelGeometry.sourceRandom(data.get(SEED), random), sourceData(data));
    }

    @Override public TextureAtlasSprite getParticleIcon(ModelData data) {
        BakedModel model = sourceModel(data.get(RemnantMemory.SOURCE));
        return model == null ? fallback.getParticleIcon() : sprite(model.getParticleIcon(sourceData(data)), false);
    }

    @Override public boolean useAmbientOcclusion() { return false; }
    @Override public boolean isGui3d() { return true; }
    @Override public boolean usesBlockLight() { return true; }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleIcon() { return fallback.getParticleIcon(); }
    @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
}
