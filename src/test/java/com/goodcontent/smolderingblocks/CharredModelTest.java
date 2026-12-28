package com.goodcontent.smolderingblocks;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.WeightedBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedEntry;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.data.ModelData;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Executes the adapter's math and native weighted-model selection, not a rendered client fixture. */
class CharredModelTest {
    @Test void remapsSpriteUvAppliesSourceOffsetAndStripsLivingVertexTint() {
        int[] original = quad();
        int[] saved = original.clone();
        int[] result = CharredModelGeometry.remap(original,
                0.25f, 0.5f, 0.125f, 0.375f, 0.5f, 1f, 0.25f, 0.75f, -0.125, 0.25, 0.0625);
        assertArrayEquals(saved, original, "Shared source baked quads must never be mutated");
        assertNotSame(original, result);
        for (int vertex = 0; vertex < 4; vertex++) {
            int base = vertex * 8;
            assertEquals(f(original[base]) - 0.125f, f(result[base]), 0.000001f);
            assertEquals(f(original[base + 1]) + 0.25f, f(result[base + 1]), 0.000001f);
            assertEquals(f(original[base + 2]) + 0.0625f, f(result[base + 2]), 0.000001f);
            assertEquals(-1, result[base + 3]);
            assertEquals(0.5f + (f(original[base + 4]) - 0.25f) * 2f, f(result[base + 4]), 0.000001f);
            assertEquals(0.25f + (f(original[base + 5]) - 0.125f) * 2f, f(result[base + 5]), 0.000001f);
            assertEquals(original[base + 6], result[base + 6], "Lightmap preserved");
            assertEquals(original[base + 7], result[base + 7], "Packed normal preserved");
        }
    }

    @Test void reloadUsesCurrentAtlasCoordinatesRatherThanCachedOldRectangles() {
        int[] original = quad();
        int[] first = CharredModelGeometry.remap(original, 0.25f, 0.5f, 0.125f, 0.375f,
                0.5f, 1f, 0.25f, 0.75f, 0, 0, 0);
        int[] reloaded = CharredModelGeometry.remap(original, 0.25f, 0.5f, 0.125f, 0.375f,
                0.0625f, 0.125f, 0.5f, 0.75f, 0, 0, 0);
        assertNotEquals(first[4], reloaded[4]);
        assertNotEquals(first[5], reloaded[5]);
        assertEquals(0.0625f, f(reloaded[4]));
        assertEquals(0.5f, f(reloaded[5]));
    }

    @Test void sourceTextureFallbackCanUseExplicitDarkColorWithoutKeepingBiomeTint() {
        int color = 0xff333333;
        int[] original = quad();
        int[] result = CharredModelGeometry.remap(original, 0.25f, 0.5f, 0.125f, 0.375f,
                0.25f, 0.5f, 0.125f, 0.375f, 0, 0, 0, color);
        for (int vertex = 0; vertex < 4; vertex++) {
            assertEquals(color, result[vertex * 8 + 3]);
            assertEquals(original[vertex * 8 + 4], result[vertex * 8 + 4]);
            assertEquals(original[vertex * 8 + 5], result[vertex * 8 + 5]);
        }
    }

    @Test void seededGeometryAndRenderTypesChooseSameNativeWeightedVariant() {
        BakedModel weighted = new WeightedBakedModel(List.of(
                WeightedEntry.wrap(new MarkerModel(7), 1),
                WeightedEntry.wrap(new MarkerModel(23), 3)));
        Set<Integer> observed = new HashSet<>();
        RandomSource unrelatedCallerRandom = RandomSource.create(998);
        for (long seed = 0; seed < 128; seed++) {
            unrelatedCallerRandom.nextLong();
            long sourceSeed = seed;
            // Observe the actual native weighted branch, then stop before ChunkRenderTypeSet's
            // fallback initializes RenderType -> Items/Blocks, which needs a Forge client bootstrap.
            // This proves branch selection only; successful render-type construction is native-fixture work.
            SelectedVariant renderTypeVariant = assertThrows(SelectedVariant.class, () ->
                    weighted.getRenderTypes(null, CharredModelGeometry.sourceRandom(sourceSeed, unrelatedCallerRandom), ModelData.EMPTY));
            int selected = weighted.getQuads(null, null,
                    CharredModelGeometry.sourceRandom(seed, unrelatedCallerRandom), ModelData.EMPTY, null).get(0).getTintIndex();
            assertEquals(selected, renderTypeVariant.marker);
            observed.add(selected);
            // Every face obtains the same seed even when unrelated caller state has advanced.
            assertEquals(selected, weighted.getQuads(null, Direction.NORTH,
                    CharredModelGeometry.sourceRandom(seed, unrelatedCallerRandom), ModelData.EMPTY, null).get(0).getTintIndex());
        }
        assertEquals(Set.of(7, 23), observed);
    }

    @Test void absentSourceSeedPreservesCallerRandomContract() {
        RandomSource fallback = RandomSource.create(2);
        assertSame(fallback, CharredModelGeometry.sourceRandom(null, fallback));
    }

    @Test void rejectsMalformedOrDegenerateQuadInputs() {
        for (int length : new int[] {12, 24, 28, 36}) {
            int[] invalid = new int[length];
            assertFalse(CharredModelGeometry.isBlockQuad(invalid));
            assertThrows(IllegalArgumentException.class, () -> CharredModelGeometry.remap(invalid,
                    0, 1, 0, 1, 0, 1, 0, 1, 0, 0, 0));
        }
        assertTrue(CharredModelGeometry.isBlockQuad(quad()));
        assertThrows(IllegalArgumentException.class, () -> CharredModelGeometry.remap(quad(),
                0, 0, 0, 1, 0, 1, 0, 1, 0, 0, 0));
    }

    private static int[] quad() {
        int[] vertices = new int[32];
        for (int vertex = 0; vertex < 4; vertex++) {
            int base = vertex * 8;
            vertices[base] = bits(vertex % 2);
            vertices[base + 1] = bits(vertex / 2);
            vertices[base + 2] = bits(0.5f);
            vertices[base + 3] = 0xff40aa22;
            vertices[base + 4] = bits(vertex % 2 == 0 ? 0.25f : 0.5f);
            vertices[base + 5] = bits(vertex / 2 == 0 ? 0.125f : 0.375f);
            vertices[base + 6] = 0x00f000f0;
            vertices[base + 7] = 0x007f0000;
        }
        return vertices;
    }

    private static int bits(float value) { return Float.floatToRawIntBits(value); }
    private static float f(int bits) { return Float.intBitsToFloat(bits); }

    private static final class SelectedVariant extends RuntimeException {
        private final int marker;
        private SelectedVariant(int marker) {
            super("Selected weighted model " + marker, null, false, false);
            this.marker = marker;
        }
    }

    private record MarkerModel(int marker) implements BakedModel {
        @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
            return List.of(new BakedQuad(new int[32], marker, Direction.UP, null, false));
        }
        @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
            throw new SelectedVariant(marker);
        }
        @Override public boolean useAmbientOcclusion() { return false; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return null; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }
}
