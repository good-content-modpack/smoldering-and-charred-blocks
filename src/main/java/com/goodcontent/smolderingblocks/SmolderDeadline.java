package com.goodcontent.smolderingblocks;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

final class SmolderDeadline {
    private static final String KEY = "SmolderUntil";
    private SmolderDeadline() {}

    static long after(long now, int duration) { return now + Math.min(duration, Long.MAX_VALUE - now); }

    static int remaining(long deadline, long now) {
        if (deadline <= 0 || deadline <= now) return 0;
        return (int) Math.min(Integer.MAX_VALUE, deadline - Math.max(0, now));
    }

    static long read(CompoundTag tag) { return tag.contains(KEY, Tag.TAG_LONG) ? Math.max(0, tag.getLong(KEY)) : 0; }

    static void write(CompoundTag tag, long deadline) {
        if (deadline > 0) tag.putLong(KEY, deadline);
    }
}
