# Better Wildfire

## Scope

Forge 1.20.1 source-derived charring for common vanilla-model burnables. This repository owns
its implementation and local fixtures.  Source verification is not
pack deployment or exact-pack acceptance.

See [bounded playtest observations](docs/playtest-observations.md) for native conversion/result diagnostics.

## Burning and remnants

Vanilla still owns fire ignition, spread, weather checks, extinguishing and its consumption
lottery. A narrow Forge `FireBlock.tryCatchFire` hook intercepts successful consumption before
the source callback/removal and replaces supported fuel with a smoldering remnant. After
`wildfire.smolderTicks` (default 80), it becomes a cold charred remnant. Remnants cannot be
consumed by fire; smoldering remnants can temporarily sustain native spread.

This is **replacement**, not cosmetic preservation of the original block. A small, non-ticking
block entity stores the original block state for geometry/rendering/save/network synchronization;
it does not retain original functionality, inventories, recipes, drops, growth or leaf decay.
There are no original-block drops on conversion, and remnants currently have no mining loot.
Doors and plants can lose another half or adjacent attachments through ordinary neighbor updates.
Collision/support geometry is derived from the stored state, but original gameplay callbacks and
occlusion/light behavior are not generally preserved. Remnants do not have an inventory or ticker.

Normal vanilla `minecraft:fire` block models, particles and crackling are suppressed; the fire
blocks and their simulation remain present. Smoldering remnants provide sparse smoke/embers and
a small light level. Soul fire, campfires, portals, entity fire overlays and entity fire damage
are not changed.

The direct ignition helper is also used by lightning and flaming arrows. It can char tagged
plants/ground and wooden doors/trapdoors that native fire does not itself consume. No periodic
player-centered conversion scan runs anymore. Legacy scanner settings `spreadChance`,
`maxIgnitionsPerTick` and `playerRadius` are retained for config compatibility, not applied to
native fire. `groundRecoveryChance` only affects legacy burnt-ground blocks.

The pinned Immersive Weathering implementation changes consumed fuel through Moonlight's
removal-event wrapper. Handled source fuel is intercepted earlier, before that removal path;
unsupported fuel remains available to upstream behavior. This ownership ordering has been
inspected in native code, but the full pack combination still requires separately authorized
exact-pack acceptance.

## Source-derived rendering

`source_remnant` delegates to the original state's baked model, including standard weighted and
multipart models. It retains source orientation, texture placement, plant silhouettes, double
plant half, slab/stair state and positional offsets. Geometry is reused, not regenerated as an
oak cube or poppy. Source identity/state persist in the remnant's `Source` NBT.

On every blocks-atlas reload, the client follows candidate blockstate/model parent/texture
references through the selected resource manager. Only those texture dependencies are processed;
it does not triple the entire pack atlas. Each distinct source texture gets charred and
smoldering sprites. The deterministic carbonization filter preserves transparency and source
luminance detail, and uses frame-local patterns while retaining animation metadata. Generated
sprites are reload-local; there is no persistent image cache. Resource-pack overrides participate.
Living biome/vertex tint is removed. Source render layers and weighted selection are retained.

Standard JSON models are the supported path, including compatible modded blocks. Custom loaders'
explicit texture references can be discovered, but their programmatic geometry/model-data/sprites
are **not certified**. Missing generated sprites emit a diagnostic and retain the source texture
with a dark vertex fallback, rather than displaying missingno or a generic flower. This fallback
is not full custom-renderer support. Native block-entity-rendered sources are excluded.

## Coverage and exclusions

Common shape admission covers full collision blocks, leaves, ordinary bush/plant models, slabs,
stairs, fences/gates, doors and trapdoors. Runtime admission also requires flammability or explicit
plant/ground tags (wooden doors/trapdoors use their wood/lava-ignition property). Non-full custom
shapes such as carpets are outside this first pass unless covered by a supported family.

- Containers and all other block-entity sources, plus `better_wildfire:protected`, are left intact
  by this overhaul's vanilla-consumption hook. Other mods' unrelated destruction is not intercepted.
- Dynamic Trees branches, dynamic foliage/saplings/fruits/rooty soil (including subclasses
  registered by add-ons), and its namespaced blocks are deliberately deferred, including its
  own block-entity forms. This deferral is checked before general container protection. No new
  automatic fire-felling adapter runs here; their upstream burning remains outside this coverage.
- TNT keeps its native callback/fuse rather than becoming inert charcoal.
- Unsupported ordinary fuel keeps its native consumption behavior. This is not a universal
  no-block-destruction guarantee.
- Legacy `burnt_*`/`smoldering_*` generic block IDs and their generated palette remain available
  for existing worlds. New source conversion does not use that generic palette. Legacy ground
  recovery remains supported. There is no migration from the former Burnt Basic mod.

The charred treatment is intentionally rough and desaturated. Native geometry/persistence tests
do not establish human approval of its appearance; that review happens in game.

## Local verification

```sh
./gradlew verifyFull stageRuntimeJar
xvfb-run -a ./gradlew verifySourceVisualHarness
```

`verifyFull` combines deterministic JVM contracts and isolated native GameTests. Native cases
exercise the actual fire tick/consumption path, container protection, source state/collision,
species/half identity, scheduled cooling, repeated fire, NBT/network payloads and explicit DT
deferral. Unit tests cover the mapped hook target, texture dependency graph, alpha/animation
metadata, carbonization and source-geometry/UV/weighted-selection math.

The **fixture-only** source visual driver creates a fresh integrated scene, checks actual baked
quads/sprites/model data, captures source/remnant pairs and repeats after a real resource reload.
It uses no synthesized mouse clicks. Software-rendered captures are not performance acceptance
or human aesthetic approval. The old `runVisualHarness` profile is a legacy-palette/DT demonstration,
not acceptance of the current source-derived system.

Fixture resources include pack metadata, a protected-tag positive control and a narrow corrected
Dynamic Trees guide conditional recipe for an upstream malformed empty recipe entry. The fixture
loads after Dynamic Trees so that correction wins. None of those fixture resources ship in the
production JAR.

## Feature boundaries

Native consumption hooks target Forge-added `tryCatchFire`/`onCaughtFire` names with
`remap=false`; client-only hooks suppress normal fire presentation, not simulation.
Keep existing generic block IDs for saved worlds. New conversions use source-state remnants.
Never use a generic flower/oak model as a source-derived rendering fallback. Preserve block
entities/protected sources; Dynamic Trees and nonstandard render/model-data integration are deferred.
