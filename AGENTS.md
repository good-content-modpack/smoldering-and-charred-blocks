# Better Wildfire

Forge 1.20.1 / Java 17; mod ID `better_wildfire`.
Deterministic: `./gradlew verifyFast`; native GameTests: `./gradlew verifyFull`.
Explicit local visual harness: `./gradlew verifyVisualHarness` (not pack acceptance).
Stage: `./gradlew stageRuntimeJar`, `build/libs/better-wildfire-0.1.0.jar`.

Read [shared workspace policy](../../better-content-modpack/docs/policies/workspace.md)
and its linked testing/disposal policies. Docs-only changes use the shared document check
and `git diff --check`, not unrelated runtime builds.
