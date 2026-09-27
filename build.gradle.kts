plugins { id("net.minecraftforge.gradle") version "6.0.54" }

val minecraftVersion = property("minecraft_version") as String
val forgeVersion = property("forge_version") as String
val modId = property("mod_id") as String
val modVersion = property("mod_version") as String
group = "com.bettercontent"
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
            mods { create(modId) { source(sourceSets.main.get()) } }
        }
        val baseClient = create("client")
        create("visualHarness") {
            parent(baseClient)
            workingDirectory(project.file("run-visual-harness"))
            property("better_content_fire.visualHarness", "true")
            args("--width", "1600", "--height", "900")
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
    compileOnly(fg.deobf("com.ferreusveritas.dynamictrees:DynamicTrees-1.20.1:1.4.10"))
    runtimeOnly(fg.deobf("com.ferreusveritas.dynamictrees:DynamicTrees-1.20.1:1.4.10"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
}

tasks.processResources {
    val props = mapOf("mod_id" to modId, "mod_name" to project.property("mod_name"), "mod_version" to modVersion,
        "minecraft_version" to minecraftVersion, "forge_version" to forgeVersion)
    inputs.properties(props)
    filesMatching("META-INF/mods.toml") { expand(props) }
}
tasks.withType<JavaCompile>().configureEach { options.release.set(17) }
tasks.withType<Test>().configureEach { useJUnitPlatform() }
tasks.named<Jar>("jar") { finalizedBy("reobfJar") }
val stageRuntimeJar by tasks.registering(Copy::class) {
    dependsOn(tasks.named("reobfJar"))
    from(layout.buildDirectory.file("reobfJar/output.jar"))
    into(layout.buildDirectory.dir("libs"))
    rename { "better-content-fire-$modVersion.jar" }
}
tasks.named("assemble") { dependsOn(stageRuntimeJar) }
tasks.register("verifyFast") { group = "verification"; dependsOn(tasks.named("check")) }
tasks.register("verifyFull") { group = "verification"; dependsOn(tasks.named("verifyFast"), tasks.named("runGameTestServer")) }
val syncGameTestStructures by tasks.registering(Copy::class) {
    from("src/main/resources/gameteststructures")
    into("run-gametest/gameteststructures")
}
tasks.matching { it.name.startsWith("prepareRunGameTestServer") }.configureEach { dependsOn(syncGameTestStructures) }
tasks.register("verifyVisualHarness") { group = "verification"; dependsOn(tasks.named("runVisualHarness")) }
