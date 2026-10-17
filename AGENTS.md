# Better Wildfire

Forge 1.20.1 / Java 17; mod ID `better_wildfire`.
Deterministic: `./gradlew verifyFast`; native GameTests: `./gradlew verifyFull`.
Source-derived native visual/model probe: `xvfb-run -a ./gradlew verifySourceVisualHarness`
(fixture-only; real resource reload; not pack or human aesthetic acceptance).
`verifyVisualHarness` is the old generic-palette/DT demonstration, not current acceptance.
Stage: `./gradlew stageRuntimeJar`, `build/libs/better-wildfire-0.1.0.jar`.

Native consumption hooks target Forge-added `tryCatchFire`/`onCaughtFire` names with
`remap=false`; client-only hooks suppress normal fire presentation, not simulation.
Keep existing generic block IDs for saved worlds. New conversions use source-state remnants.
Never use a generic flower/oak model as a source-derived rendering fallback. Preserve block
entities/protected sources; Dynamic Trees and nonstandard render/model-data integration are deferred.
The fixture metadata, corrected upstream DT guide recipe and visual driver must not ship in the
runtime JAR. `syncDevMixinRefmap` exposes the generated refmap to native development launches.

Read [shared workspace policy](../../better-content-modpack/docs/policies/workspace.md)
and its linked testing/disposal policies. Docs-only changes use the shared document check
and `git diff --check`, not unrelated runtime builds.
