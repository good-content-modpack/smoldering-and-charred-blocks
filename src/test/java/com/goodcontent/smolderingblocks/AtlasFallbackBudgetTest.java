package com.goodcontent.smolderingblocks;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AtlasFallbackBudgetTest {
    @Test void supplementalSpritesBoundBothPixelAreaAndCount() throws Exception {
        var pixels = new AtlasFallbackBudget();
        assertFalse(pixels.admit(header(65536, 65536)));
        assertFalse(pixels.admit(header(-1, 32)));
        assertTrue(pixels.admit(header(256, 512)));
        assertTrue(pixels.admit(header(512, 256)));
        assertFalse(pixels.hasRoom());
        var tiny = new AtlasFallbackBudget();
        for (int i = 0; i < 512; i++) assertTrue(tiny.admit(header(1, 1)));
        assertFalse(tiny.admit(header(1, 1)));
    }

    @Test void truncatedAndNonPngHeadersCannotConsumeTheBudget() throws Exception {
        var budget = new AtlasFallbackBudget();
        assertThrows(EOFException.class, () -> budget.admit(new ByteArrayInputStream(new byte[]{1, 2, 3})));
        assertFalse(budget.admit(new ByteArrayInputStream(new byte[24])));
        assertTrue(budget.admit(header(512, 512)));
    }

    private static ByteArrayInputStream header(int width, int height) {
        return new ByteArrayInputStream(ByteBuffer.allocate(24).putLong(0x89504e470d0a1a0aL)
                .putInt(13).putInt(0x49484452).putInt(width).putInt(height).array());
    }
}
