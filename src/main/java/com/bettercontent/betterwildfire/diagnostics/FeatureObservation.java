package com.bettercontent.betterwildfire.diagnostics;

/** Natural fire hooks update fixed primitive counters; only native lifecycle boundaries emit. */
public final class FeatureObservation {
    public enum Outcome { COMMITTED, DEFERRED_UNLOADED, REJECTED_SOURCE, REJECTED_WRITE, ABORTED_MEMORY }
    private static final Counts COUNTS = new Counts();
    private FeatureObservation() {}
    public static void record(PlaytestLog log, Outcome outcome) { if (log.enabled("conversion")) COUNTS.record(outcome); }
    public static void tick(PlaytestLog log) { if (log.enabled("conversion")) COUNTS.tick(log); }
    public static void stopped(PlaytestLog log) { COUNTS.flush(log); COUNTS.reset(); }
    public static final class Counts {
        private long committed, unloaded, sourceRejected, writeRejected, aborted;
        private int ticks;
        public void record(Outcome outcome) {
            switch (outcome) {
                case COMMITTED -> committed++;
                case DEFERRED_UNLOADED -> unloaded++;
                case REJECTED_SOURCE -> sourceRejected++;
                case REJECTED_WRITE -> writeRejected++;
                case ABORTED_MEMORY -> aborted++;
            }
        }
        public long total() { return committed + unloaded + sourceRejected + writeRejected + aborted; }
        public void tick(PlaytestLog log) { if (++ticks >= 600) { ticks = 0; flush(log); } }
        public void flush(PlaytestLog log) {
            if (total() == 0) return;
            if (log.enabled("conversion")) {
                long c = committed, u = unloaded, s = sourceRejected, w = writeRejected, a = aborted;
                log.event("conversion", "remnant.batch", "server", "observed", "native_tick_window", () -> PlaytestLog.fields(
                    "attempted", c + u + s + w + a, "committed", c, "deferred_unloaded", u,
                    "rejected_source", s, "rejected_write", w, "aborted_memory", a));
            }
            committed = unloaded = sourceRejected = writeRejected = aborted = 0;
        }
        public void reset() { committed = unloaded = sourceRejected = writeRejected = aborted = 0; ticks = 0; }
    }
}
