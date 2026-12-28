package com.goodcontent.smolderingblocks;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class GroundRecoveryTest {
    @Test void missingMalformedAndCyclicRecoveryTargetsUseDirt() {
        var tag = new CompoundTag();
        var dirt = new ResourceLocation("minecraft:dirt");
        assertEquals(dirt, GroundMemory.readRecovery(tag));
        for (String invalid : new String[] {"not an id", "smoldering_blocks:burnt_ground", "smoldering_blocks:smoldering_ground"}) {
            tag.putString("Recovery", invalid);
            assertEquals(dirt, GroundMemory.readRecovery(tag));
        }
    }

    @Test void validRecoveryTargetsRemainExactDuringPhaseTransfer() {
        var tag = new CompoundTag();
        tag.putString("Recovery", "minecraft:podzol");
        assertEquals(new ResourceLocation("minecraft:podzol"), GroundMemory.safeRecovery(GroundMemory.readRecovery(tag)));
        tag.putString("Recovery", "another_mod:burnt_ground");
        assertEquals(new ResourceLocation("another_mod:burnt_ground"), GroundMemory.safeRecovery(GroundMemory.readRecovery(tag)));
    }
}
