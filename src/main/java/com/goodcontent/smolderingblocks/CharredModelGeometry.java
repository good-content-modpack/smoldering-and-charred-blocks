package com.goodcontent.smolderingblocks;

import net.minecraft.util.RandomSource;

/** Stateless geometry adapter shared by the model and its Minecraft-client-free math tests. */
final class CharredModelGeometry {
    // Forge 1.20.1 BLOCK vertices include packed light and the normal after UV.
    private static final int BLOCK_STRIDE = 8;
    private CharredModelGeometry() { }

    static boolean isBlockQuad(int[] vertices) { return vertices.length == 4 * BLOCK_STRIDE; }

    static RandomSource sourceRandom(Long sourceSeed, RandomSource fallback) {
        return sourceSeed == null ? fallback : RandomSource.create(sourceSeed);
    }

    /** Copies a BLOCK-format quad without mutating its baked source or non-color/position/UV fields. */
    static int[] remap(int[] source, float oldU0, float oldU1, float oldV0, float oldV1,
            float newU0, float newU1, float newV0, float newV1, double x, double y, double z) {
        return remap(source, oldU0, oldU1, oldV0, oldV1, newU0, newU1, newV0, newV1, x, y, z, -1);
    }

    static int[] remap(int[] source, float oldU0, float oldU1, float oldV0, float oldV1,
            float newU0, float newU1, float newV0, float newV1, double x, double y, double z, int color) {
        if (!isBlockQuad(source)) {
            throw new IllegalArgumentException("Expected four BLOCK-format vertices");
        }
        if (oldU0 == oldU1 || oldV0 == oldV1) throw new IllegalArgumentException("Degenerate source sprite");
        int[] result = source.clone();
        for (int vertex = 0; vertex < 4; vertex++) {
            int base = vertex * BLOCK_STRIDE;
            result[base] = bits(value(source[base]) + (float) x);
            result[base + 1] = bits(value(source[base + 1]) + (float) y);
            result[base + 2] = bits(value(source[base + 2]) + (float) z);
            result[base + 3] = color;
            result[base + 4] = bits(newU0 + (value(source[base + 4]) - oldU0) / (oldU1 - oldU0) * (newU1 - newU0));
            result[base + 5] = bits(newV0 + (value(source[base + 5]) - oldV0) / (oldV1 - oldV0) * (newV1 - newV0));
        }
        return result;
    }

    private static float value(int bits) { return Float.intBitsToFloat(bits); }
    private static int bits(float value) { return Float.floatToRawIntBits(value); }
}
