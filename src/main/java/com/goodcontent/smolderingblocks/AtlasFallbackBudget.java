package com.goodcontent.smolderingblocks;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Extra tag-independent candidates never expand the normal atlas path without a fixed budget. */
final class AtlasFallbackBudget {
    static final int MAX_BLOCKS = 1024;
    private static final long PNG_SIGNATURE = 0x89504e470d0a1a0aL;
    private static final int MAX_SPRITES = 512;
    private static final long MAX_PIXELS = 512L * 512L;
    private int sprites;
    private long pixels;

    boolean hasRoom() { return sprites < MAX_SPRITES && pixels < MAX_PIXELS; }

    boolean admit(InputStream input) throws IOException {
        var read = new DataInputStream(input);
        if (!hasRoom() || read.readLong() != PNG_SIGNATURE || read.readInt() != 13 || read.readInt() != 0x49484452)
            return false;
        int width = read.readInt(), height = read.readInt();
        if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS - pixels) return false;
        sprites++;
        pixels += (long) width * height;
        return true;
    }
}
