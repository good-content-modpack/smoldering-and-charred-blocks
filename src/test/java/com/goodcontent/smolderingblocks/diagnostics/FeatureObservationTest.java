package com.goodcontent.smolderingblocks.diagnostics;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

final class FeatureObservationTest {
    public static void main(String[] args) { new FeatureObservationTest().coalescedPrimitiveConservationAbortAndOff(); }
    @Test void coalescedPrimitiveConservationAbortAndOff() {
        var records = new ArrayList<String>(); boolean[] enabled = {false};
        var log = new PlaytestLog("smoldering_blocks", new PlaytestLog.Sink() {
            public boolean enabled(String c, String l) { return enabled[0]; }
            public void write(String c, String l, String text) { records.add(text); }
        }, () -> 0L, new Properties());
        FeatureObservation.record(log, FeatureObservation.Outcome.COMMITTED);
        enabled[0] = true;
        for (int i = 0; i < 600; i++) FeatureObservation.tick(log);
        assertTrue(records.isEmpty(), "disabled natural hook must not accumulate");
        var counts = new FeatureObservation.Counts();
        for (int i = 0; i < 1000; i++) counts.record(FeatureObservation.Outcome.COMMITTED);
        for (int i = 0; i < 2; i++) counts.record(FeatureObservation.Outcome.DEFERRED_UNLOADED);
        for (int i = 0; i < 3; i++) counts.record(FeatureObservation.Outcome.REJECTED_SOURCE);
        counts.record(FeatureObservation.Outcome.REJECTED_WRITE);
        counts.record(FeatureObservation.Outcome.ABORTED_MEMORY);
        assertEquals(1007, counts.total());
        for (int i = 0; i < 599; i++) counts.tick(log);
        assertTrue(records.isEmpty(), "no per-voxel/random-tick details");
        counts.tick(log);
        assertEquals(1, records.size());
        assertTrue(records.get(0).contains("event=remnant.batch"));
        assertTrue(records.get(0).contains("attempted=1007 committed=1000 deferred_unloaded=2 rejected_source=3 rejected_write=1 aborted_memory=1"));
        assertEquals(0, counts.total());
        counts.flush(log); assertEquals(1, records.size(), "no duplicate drain");
        assertTrue(records.stream().noneMatch(s -> s.contains("pos=") || s.contains("seed=") || s.contains("nbt=") || s.contains(" source=")));
        counts.record(FeatureObservation.Outcome.COMMITTED); counts.reset(); counts.flush(log);
        assertEquals(1, records.size(), "server boundary discards old counters");
        FeatureObservation.stopped(log);
    }
}
