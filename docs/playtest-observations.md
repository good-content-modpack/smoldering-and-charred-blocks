# Bounded playtest observations

## Authority and feature scope

This repository owns the observations at `CharredRemnants.tryChar`. Authoritative source remains the
behavior owner; the local full gate tests native behavior. Logging source/privacy contracts
are not pack runtime, performance or visual acceptance.

Natural hooks update fixed primitive attempted/committed/deferred-unloaded/rejected-source/rejected-write/aborted-memory counters. Commit is counted only after source memory exists and cooling is scheduled; a missing-memory exception increments aborted and still propagates unchanged. No per-voxel, per-cooling-step or random-tick detail is emitted, even at DEBUG. A single coalesced window record is emitted after600 existing native END-server-ticks or at stop; counters reset without retaining a world, position, seed, source ID, source NBT or mesh. Dynamic Trees stays deferred/native-owned. No fire RNG, native scan, extra thread or disk diagnostic ledger is added.

## Controls, bounds and lifecycle

The existing loader SLF4J backend owns `bc.playtest.better_wildfire.*`; no runtime provider
is bundled. Startup reports real mod version, effective loaded instrumentation and own-artifact
source metadata when available, otherwise UNKNOWN. Metadata is bounded and read only from this
mod's exact Forge ModFile at initialization. Normal standalone logging stays INFO; an explicitly
selected DEBUG profile enables causal records. One process-local instance shares 120 detail
records/minute, burst20, bounded256 aggregation keys and 2048-character single-line records.
Native END-server-tick boundaries coalesce monotonic30-second summaries; server stop clears
keys without replenishing the bucket or rearming TRACE. Actual failures preserve existing
normal severity/stack traces independently of detail suppression.

Focused TRACE remains default off and requires `bc.playtest.trace.better_wildfire.dimension`
and exactly one `.subject` UUID or `.pos=x,y,z`; the once-per-process window begins on the first
matching detail and expires at60seconds/1000records, also constrained by the common bucket.
These feature boundaries currently emit causal DEBUG, not per-tick/per-frame TRACE. The helper
supports focused details but a focus property does not invent an uninstrumented native observer.
Hot diagnostics guard before native context/field creation; no extra inventory/chunk scan,
RNG draw, entity construction, packet or persistent ledger is added.

## Native source fixture boundary

The full gate uses a retained fresh `run-gametest/attempts/<UUID>` directory from the actual
Forge RunConfig. It leaves legacy directories/evidence untouched, creates absent properties
with native defaults only, checks preservation/strict ERROR-FATAL negatives in a pure guard,
and requires exactly12 authored native cases plus no ERROR/FATAL/failed mixin operation.
This fixture and counter wiring still require a fresh full gate; a pure pass is not native
or visual acceptance. Visual-harness actions are not part of this source-only gate launch.

## Verification boundary

The unchanged shared helper contract covers off/lazy behavior, escaping/truncation,
budget/cardinality/overflow/fakeclock/reset/focus and own-metadata validation. The actual production-used pure counter test exercises1007 natural outcomes without detail until the window boundary, exact conservation including aborted memory, disabled admission, no duplicate drain and stop reset/privacy. The supplementary owner-specific source contract asserts wiring/privacy markers, not native success. Existing native
feature tests and the owning documented full gate remain required before publication. Exact
candidate gameplay, paired native UI review where relevant and performance acceptance are
separate; do not infer them from a causal log or a source-only pass.
