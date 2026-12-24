package com.goodcontent.smolderingblocks;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CharredTexturesTest {
    @Test void preservesEveryAlphaValueInBothStages() {
        for (int a = 0; a < 256; a++) {
            int pixel = (a << 24) | 0x38adfc;
            for (boolean smoldering : new boolean[] {false, true}) {
                assertEquals(a, CharredTextures.transform(pixel, 4, 7, smoldering) >>> 24);
            }
        }
    }

    @Test void transparentPixelsRemainByteIdentical() {
        assertEquals(0x0045abcd, CharredTextures.transform(0x0045abcd, 0, 0, true));
        assertEquals(0, CharredTextures.transform(0, 6, 3, false));
    }

    @Test void charredPixelsAreDarkNearlyNeutralAndRetainSourceContrast() {
        int dark = CharredTextures.transform(0xff000000, 8, 3, false);
        int light = CharredTextures.transform(0xffffffff, 8, 3, false);
        assertTrue((light & 255) > (dark & 255));
        assertTrue((light & 255) < 64);
        assertEquals(3, (light & 255) - ((light >>> 8) & 255));
        assertEquals(2, ((light >>> 8) & 255) - ((light >>> 16) & 255));
    }

    @Test void spatialPatternIsDeterministicAndNonUniform() {
        Set<Integer> values = new HashSet<>();
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int value = CharredTextures.transform(0xff77aadd, x, y, false);
            assertEquals(value, CharredTextures.transform(0xff77aadd, x, y, false));
            values.add(value);
        }
        assertTrue(values.size() >= 6);
    }

    @Test void smolderingHasSparseWarmFissuresNotUniformTint() {
        int fissures = 0;
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            int cold = CharredTextures.transform(0xff7799bb, x, y, false);
            int hot = CharredTextures.transform(0xff7799bb, x, y, true);
            if (hot != cold) {
                fissures++;
                assertTrue((hot & 255) > 130);
                assertTrue((hot & 255) > ((hot >>> 8) & 255) * 2);
            }
        }
        assertTrue(fissures > 20 && fissures < 150, "Sparse ember count: " + fissures);
    }

    @Test void frameLocalCoordinatesKeepRepeatedAnimationFramesIdentical() {
        // Non-square 8x4 frames in a 16x12 sheet exercise both axis resets.
        for (int y = 0; y < 12; y++) for (int x = 0; x < 16; x++) {
            assertEquals(CharredTextures.transform(0xffeeccaa, x % 8, y % 4, true),
                    CharredTextures.transform(0xffeeccaa, (x + 8) % 8, (y + 4) % 4, true));
        }
    }
}
