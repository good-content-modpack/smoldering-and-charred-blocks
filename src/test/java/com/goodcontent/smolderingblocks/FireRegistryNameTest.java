package com.goodcontent.smolderingblocks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class FireRegistryNameTest {
    @Test void legacyRegistryPathsAreUnchangedOnTurkishJvm() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            for (var shape : FireBlocks.Shape.values()) {
                String expected = shape.name().toLowerCase(Locale.ENGLISH);
                assertEquals("smoldering_" + expected, shape.registryPath(true));
                assertEquals("burnt_" + expected, shape.registryPath(false));
            }
            assertEquals("smoldering_solid", FireBlocks.Shape.SOLID.registryPath(true));
        } finally { Locale.setDefault(previous); }
    }
}
