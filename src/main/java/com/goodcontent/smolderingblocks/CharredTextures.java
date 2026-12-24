package com.goodcontent.smolderingblocks;

/** Pure ABGR pixel transform; coordinates are local to an animation frame, never the sheet. */
public final class CharredTextures {
    private CharredTextures() { }

    public static int transform(int abgr, int x, int y, boolean smoldering) {
        int alpha = abgr & 0xff000000;
        // Transparent cutouts must stay cutouts, including their invisible RGB payload.
        if (alpha == 0) return abgr;
        int red = abgr & 255;
        int green = (abgr >>> 8) & 255;
        int blue = (abgr >>> 16) & 255;
        int luminance = (54 * red + 183 * green + 19 * blue) >>> 8;
        int pattern = spatialHash(x, y);
        int charcoal = 9 + luminance * 43 / 255 + (pattern & 7);
        int r = charcoal + 3;
        int g = charcoal;
        int b = Math.max(0, charcoal - 2);
        // Sparse hot fissures, not a uniform red overlay. Original luminance remains visible.
        if (smoldering && (pattern & 63) < 5) {
            r = 134 + luminance * 100 / 255;
            g = 28 + luminance * 46 / 255;
            b = 8 + luminance * 9 / 255;
        }
        return alpha | (b << 16) | (g << 8) | r;
    }

    private static int spatialHash(int x, int y) {
        int hash = x * 0x1f123bb5 ^ y * 0x5f356495 ^ 0x632be5ab;
        hash ^= hash >>> 16;
        hash *= 0x7feb352d;
        return hash ^ (hash >>> 15);
    }
}
