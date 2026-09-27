# Better Content Fire

Forge 1.20.1 custom mod. Run `./gradlew verifyFast` for source checks, `./gradlew verifyFull` for the isolated GameTest server, and `./gradlew verifyVisualHarness` for client screenshots. Stage only the reobfuscated `build/libs/better-content-fire-0.1.0.jar` with `./gradlew stageRuntimeJar`. Keep generated worlds, screenshots, caches, and JARs untracked. Commit coherent validated changes; push only when a remote exists and required checks pass. Pack deployment and pack suites follow the modpack's separate policy.
