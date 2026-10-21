package com.bettercontent.betterwildfire.diagnostics;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
/** Supplementary wiring/privacy invariant, not the actual emitter or native behavior test. */
final class LoggingBoundaryTest {
    @Test void authoritativeFeatureBoundaryAndPrivacyRemainExplicit() throws Exception {
        String source = Files.readString(Path.of("src/main/java/com/bettercontent/betterwildfire/CharredRemnants.java")) +
            Files.readString(Path.of("src/main/java/com/bettercontent/betterwildfire/diagnostics/FeatureObservation.java"));
        assertTrue(source.contains("FeatureObservation.record"), "FeatureObservation.record");
        assertTrue(source.contains("remnant.batch"), "remnant.batch");
        assertTrue(source.contains("ABORTED_MEMORY"), "ABORTED_MEMORY");
        assertTrue(source.contains("native_tick_window"), "native_tick_window");
        assertFalse(source.contains("fields(\"nbt\""));
        assertFalse(source.contains("fields(\"payload\""));
        assertFalse(source.contains("fields(\"seed\""));
        assertTrue(source.contains("enabled("));
    }
}
