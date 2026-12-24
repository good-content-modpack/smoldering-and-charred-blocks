plugins {
    id("net.minecraftforge.gradle") version "6.0.54"
    id("org.spongepowered.mixin") version "0.7.38"
}

val minecraftVersion = property("minecraft_version") as String
val forgeVersion = property("forge_version") as String
val modId = property("mod_id") as String
val modVersion = property("mod_version") as String
group = "com.goodcontent"
version = modVersion
base { archivesName.set(property("artifact_name") as String) }
java { toolchain.languageVersion.set(JavaLanguageVersion.of(17)); withSourcesJar() }
val fixture by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations[fixture.implementationConfigurationName].extendsFrom(configurations.implementation.get())
configurations[fixture.runtimeOnlyConfigurationName].extendsFrom(configurations.runtimeOnly.get())

repositories {
    mavenCentral()
    maven("https://maven.minecraftforge.net")
    maven("https://maven.ithundxr.dev/mirror")
}

minecraft {
    mappings("official", minecraftVersion)
    copyIdeResources = true
    runs {
        configureEach {
            workingDirectory(project.file("run"))
            property("forge.logging.console.level", "info")
            property("mixin.env.remapRefMap", "true")
            property("mixin.env.refMapRemappingFile", file("build/createSrgToMcp/output.srg").absolutePath)
            mods { create(modId) { source(sourceSets.main.get()) } }
        }
        val baseClient = create("client")
        create("visualHarness") {
            parent(baseClient)
            workingDirectory(project.file("run-visual-harness"))
            property("smoldering_blocks.visualHarness", "true")
            args("--width", "1600", "--height", "900")
            mods { create("fire_fixture") { source(fixture) } }
        }
        create("sourceVisualHarness") {
            parent(baseClient)
            jvmArgs("-Xmx4G", "-XX:ActiveProcessorCount=4")
            workingDirectory(project.file("run-source-visual"))
            property("smoldering_blocks.sourceVisualHarness", "true")
            args("--width", "1600", "--height", "1000")
            mods { create("fire_fixture") { source(fixture) } }
        }
        create("server") { arg("--nogui") }
        create("gameTestServer") {
            workingDirectory(project.file("run-gametest"))
            property("forge.enableGameTest", "true")
            property("forge.gameTestServer", "true")
            property("forge.enabledGameTestNamespaces", "$modId,minecraft")
            arg("--nogui")
            mods { create("fire_fixture") { source(fixture) } }
        }
    }
}

dependencies {
    minecraft("net.minecraftforge:forge:$minecraftVersion-$forgeVersion")
    compileOnly(fg.deobf("com.ferreusveritas.dynamictrees:DynamicTrees-1.20.1:1.4.11"))
    runtimeOnly(fg.deobf("com.ferreusveritas.dynamictrees:DynamicTrees-1.20.1:1.4.11"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
}

tasks.processResources {
    val props = mapOf("mod_id" to modId, "mod_name" to project.property("mod_name"), "mod_version" to modVersion,
        "minecraft_version" to minecraftVersion, "forge_version" to forgeVersion)
    inputs.properties(props)
    filesMatching("META-INF/mods.toml") { expand(props) }
}
tasks.withType<JavaCompile>().configureEach { options.release.set(17) }
tasks.withType<Test>().configureEach { useJUnitPlatform() }
tasks.named<Jar>("jar") {
    manifest.attributes("MixinConfigs" to "smoldering_blocks.mixins.json")
    filesMatching("smoldering_blocks.refmap.json") { duplicatesStrategy = DuplicatesStrategy.EXCLUDE }
    finalizedBy("reobfJar")
}
mixin {
    add(sourceSets.main.get(), "smoldering_blocks.refmap.json")
    config("smoldering_blocks.mixins.json")
}
val stageRuntimeJar by tasks.registering(Copy::class) {
    dependsOn(tasks.named("reobfJar"))
    from(layout.buildDirectory.file("reobfJar/output.jar"))
    into(layout.buildDirectory.dir("libs"))
    rename { "smoldering-and-charred-blocks-$modVersion.jar" }
}
tasks.named("assemble") { dependsOn(stageRuntimeJar) }
tasks.register("verifyFast") { group = "verification"; dependsOn(tasks.named("check")) }
tasks.register("verifyFull") { group = "verification"; dependsOn(tasks.named("verifyFast"), tasks.named("runGameTestServer")) }
apply(from = "gradle/native-gametest-fixture.gradle")
val syncGameTestStructures by tasks.registering(Copy::class) {
    from("src/main/resources/gameteststructures")
    into("run-gametest/gameteststructures")
}
tasks.matching { it.name.startsWith("prepareRunGameTestServer") }.configureEach { dependsOn(syncGameTestStructures) }
tasks.register("verifyVisualHarness") { group = "verification"; dependsOn(tasks.named("runVisualHarness")) }
// MixinGradle adds the AP refmap to production jars, but native dev launches also
// need it on their resources classpath. Keep this separate from processResources
// so compilation/resource processing never acquire a circular dependency.
val syncDevMixinRefmap by tasks.registering(Copy::class) {
    dependsOn(tasks.named("compileJava"), tasks.named("processResources"))
    from(layout.buildDirectory.file("tmp/compileJava/smoldering_blocks.refmap.json"))
    // FML's MOD_CLASSES roots include the actual main resourcesDir, not arbitrary
    // SourceSetOutput directories. Place the dev refmap on that real module root.
    into(layout.buildDirectory.dir("resources/main"))
    doLast {
        check(layout.buildDirectory.file("resources/main/smoldering_blocks.refmap.json").get().asFile.isFile) {
            "Mixin annotation processor did not generate the dev refmap"
        }
    }
}
// Both resource writers are ordered: sync runs after processResources. Every
// downstream consumer of the main output explicitly waits for the final writer;
// compileJava itself must remain independent to avoid a compilation/sync cycle.
tasks.withType<JavaCompile>().configureEach {
    if (name != "compileJava") dependsOn(syncDevMixinRefmap)
}
tasks.withType<Test>().configureEach { dependsOn(syncDevMixinRefmap) }
tasks.withType<Jar>().configureEach { dependsOn(syncDevMixinRefmap) }
tasks.matching { it.name == "classes" || it.name == "addMixinsToJar" || it.name.startsWith("prepareRun") }
    .configureEach { dependsOn(syncDevMixinRefmap) }
tasks.matching { it.name == "runGameTestServer" }.configureEach { mustRunAfter(tasks.named("verifyFast")) }
tasks.matching { it.name == "runSourceVisualHarness" }.configureEach {
    doFirst {
        val previousLog = file("run-source-visual/logs/latest.log")
        check(!previousLog.exists() || previousLog.delete()) { "Cannot clear previous source visual log" }
        listOf("01-source-charred-before-reload.png", "02-source-charred-after-reload.png").forEach {
            val previousCapture = file("run-source-visual/screenshots/$it")
            check(!previousCapture.exists() || previousCapture.delete()) { "Cannot clear previous native capture $it" }
        }
    }
}
tasks.register("verifySourceVisualHarness") {
    group = "verification"
    dependsOn("runSourceVisualHarness")
    doLast {
        val log = file("run-source-visual/logs/latest.log")
        check(log.isFile) { "Current source visual run did not write latest.log" }
        val marker = "WILDFIRE_SOURCE_VISUAL "
        val records = log.readLines().filter { marker in it }.map { it.substringAfter(marker).trim() }
        check(records.none { it.startsWith("FAIL") }) { "Source visual harness reported FAIL; see $log" }
        check(records.count { it.startsWith("PASS") } == 1 &&
            records.count { it == "PASS samples=16 stages=smoldering,charred reloads=1 screenshots=2 human_acceptance=PENDING" } == 1) {
            "Missing/duplicate/invalid source visual PASS; see $log"
        }
        val rounds = listOf("smoldering", "charred-before-reload", "charred-after-reload")
        check(records.count { it.startsWith("probe-ok ") } == rounds.size) { "Expected exactly three native model probes; see $log" }
        rounds.forEach { round ->
            val pattern = Regex("probe-ok round=$round samples=16 quads=[1-9][0-9]*")
            check(records.count { pattern.matches(it) } == 1) { "Missing/duplicate model probe $round; see $log" }
        }
        val captures = listOf("01-source-charred-before-reload.png", "02-source-charred-after-reload.png")
        check(records.count { it.startsWith("captured=") } == captures.size) { "Expected exactly two native captures; see $log" }
        captures.forEach { name ->
            check(records.count { it == "captured=$name" } == 1 && file("run-source-visual/screenshots/$name").isFile) {
                "Missing/duplicate current native capture $name; see $log"
            }
        }
        check(records.count { it == "reload-requested" } == 1) { "Expected exactly one actual reload request; see $log" }
    }
}
