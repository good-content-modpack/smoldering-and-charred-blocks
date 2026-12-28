package com.goodcontent.smolderingblocks;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SmolderDeadlineTest {
    @Test void replacedRemnantCannotCoolAtOldDeadlineEvenAfterSaveReload() {
        long oldEnd = SmolderDeadline.after(100, 30);
        long newEnd = SmolderDeadline.after(125, 30);
        var saved = new CompoundTag();
        SmolderDeadline.write(saved, newEnd);
        long fromSave = SmolderDeadline.read(saved.copy());
        assertEquals(newEnd, fromSave);
        assertEquals(25, SmolderDeadline.remaining(fromSave, oldEnd));
        assertEquals(1, SmolderDeadline.remaining(fromSave, 154));
        assertEquals(0, SmolderDeadline.remaining(fromSave, 155));
    }

    @Test void legacyOrMalformedDeadlineKeepsTheExistingTickFallback() {
        var saved = new CompoundTag();
        assertEquals(0, SmolderDeadline.read(saved));
        saved.putDouble("SmolderUntil", 30.0);
        assertEquals(0, SmolderDeadline.read(saved));
        assertEquals(Long.MAX_VALUE, SmolderDeadline.after(Long.MAX_VALUE - 4, 30));
    }
}
