# Better Wildfire

## Scope and authority

This repository owns its mod-specific behavior and authoring inputs. Read [local instructions](AGENTS.md)
and the [shared documentation/policy index](../../better-content-modpack/docs/README.md).


Forge 1.20.1 fire simulation for Better Content. Vanilla fire, lightning, and burning arrows can turn eligible blocks into normalized smoldering shapes, then into charred shapes. The mod supports ground, full blocks, leaves, slabs, stairs, fences, fence gates, doors, trapdoors, and plants. It keeps shared properties such as stair facing and door half where the target shape supports them. Block entities and the `better_wildfire:protected` block tag are protected.

The client builds the charred textures, models, and blockstates from vanilla resource templates when it starts. All source woods use the same charred shape palette. The `better_wildfire:burnable_ground` and `better_wildfire:burnable_plants` tags extend the ecological source list; their optional entries allow the mod to run without those other mods. Spread has a per tick ignition budget, responds to rain and biome temperature, and pauses beyond the configured player radius.

Burnt ground remembers whether its source should recover to dirt or an available bare Unearthed regolith. Native grass or grassy regolith spread can then recolonize it. With Dynamic Trees installed, burning a branch uses its native falling tree entity.

This is a clean break from Burnt Basic. It does not remap old Burnt blocks in saved worlds.

## Verification

- `./gradlew verifyFull stageRuntimeJar --offline` compiles and runs the isolated GameTest server, then stages the reobfuscated runtime JAR under `build/libs/`.
- `xvfb-run -a ./gradlew runVisualHarness --offline` starts a small integrated world with only Forge, this mod, Dynamic Trees, and a tiny fixture mod. It captures eleven labeled scenes under `run-visual-harness/screenshots/`.

The visual driver is enabled only in the `runVisualHarness` profile. Generated worlds, client caches, logs, and screenshots are ignored by Git.
