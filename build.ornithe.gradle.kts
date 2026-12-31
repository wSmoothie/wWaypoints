import net.ornithemc.ploceus.api.PloceusGradleExtensionApi
import org.gradle.api.tasks.bundling.AbstractArchiveTask

// Minecraft 1.8.9 on Ornithe: Fabric Loader with OSL instead of Fabric API, and Feather mappings layered by ploceus.
// The shared source is written against Mojang names; Stonecutter replacements point the 1.8.9 build at the shims in
// src/legacy (see stonecutter.gradle.kts), and the parts that cannot be shimmed are excluded below until ported.
plugins {
    id("dev.kikugie.loom-back-compat")
}

apply(from = rootProject.file("gradle/resource-pack-metadata.gradle.kts"))
// release-version.txt (the backend version header) and the GUI warmup list; its newer-version mixin config is removed below
apply(from = rootProject.file("build.mixin-resources.gradle.kts"))
pluginManager.apply("ploceus")
val ploceus = extensions.getByType<PloceusGradleExtensionApi>()
ploceus.setIntermediaryGeneration(2)

version = "${property("mod.version")}+1.8.9"
group = property("mod.group") as String
base.archivesName = "${property("mod.name")} ${property("mod.version")} Ornithe 1.8.9"

repositories {
    maven("https://libraries.minecraft.net/") {
        name = "Mojang"
        content { includeGroup("com.mojang") }
    }
}

// Matches "java": ">=21" in src/legacy/resources/fabric.mod.json; 1.8.9 itself runs on any current JDK.
val requiredJava = JavaVersion.VERSION_21

// 1.8.9 has no bundled server jar, so Loom can't split client and common code: both compile into main.
loom {

    runConfigs.all {
        runDirectory = rootProject.file(providers.gradleProperty("wwaypointsParityRun").getOrElse("run/${sc.current.project}"))
        // -Pwwaypoints.devWorld=<name> opens that flat creative world from the title screen (1.8.9 has no quick play)
        providers.gradleProperty("wwaypoints.devWorld").orNull?.let { vmArg("-Dwwaypoints.devWorld=$it") }
        providers.gradleProperty("wwaypoints.devSeed").orNull?.let { vmArg("-Dwwaypoints.devSeed=$it") }
    }
}

// Ported a package at a time: everything not yet compiling on 1.8.9 is left out of this node.
val legacyIncludes = rootProject.file("legacy/included-sources.txt").readLines()
    .map(String::trim)
    .filter { it.isNotEmpty() && !it.startsWith("#") }

// The client source set exists so Stonecutter processes src/client for this node; its processed sources are
// compiled as part of main.
val client = sourceSets.create("client")
sourceSets.main {
    java {
        srcDirs(client.java.srcDirs)
        srcDir(rootProject.file("src/legacy/java"))
        setIncludes(legacyIncludes)
    }
    resources {
        srcDirs(client.resources.srcDirs)
        srcDir(rootProject.file("src/legacy/resources"))
    }
}

// The shared unit tests run against the 1.8.9 build too, except the few listed here.
val legacyExcludedTests = rootProject.file("legacy/excluded-tests.txt").readLines()
    .map(String::trim)
    .filter { it.isNotEmpty() && !it.startsWith("#") }
sourceSets.test {
    java.setExcludes(legacyExcludedTests)
}

// 1.8.9 has its own descriptor and mixin config (src/legacy/resources); the newer versions' ones don't apply.
tasks.processResources {
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    exclude("wwaypoints.client.mixins.json", "wwaypoints.accesswidener", "META-INF/neoforge.mods.toml", "META-INF/mods.toml", "quilt.mod.json")
    filesMatching("fabric.mod.json") {
        if (file.absolutePath.contains("legacy")) expand(mapOf("version" to project.property("mod.version"))) else exclude()
    }
    // 1.8.9 reads key=value .lang files named like en_US.lang, not the newer JSON ones
    doLast {
        destinationDir.resolve("wwaypoints.client.mixins.json").delete()
        destinationDir.walkTopDown().filter { it.isFile && it.extension == "json" && it.parentFile.name == "lang" }.forEach { json ->
            @Suppress("UNCHECKED_CAST")
            val entries = groovy.json.JsonSlurper().parse(json) as Map<String, Any?>
            val name = json.nameWithoutExtension.split('_').let { if (it.size == 2) it[0] + "_" + it[1].uppercase() else json.nameWithoutExtension }
            json.resolveSibling("$name.lang").writeText(
                entries.entries.joinToString("\n", postfix = "\n") { (key, value) -> "$key=" + value.toString().replace('\n', ' ') },
                Charsets.UTF_8)
        }
    }
}
apply(from = rootProject.file("gradle/version-parity.gradle.kts"))
tasks.named("compileJava") { dependsOn("stonecutterGenerateClient") }
tasks.named("processResources") { dependsOn("stonecutterGenerateClient") }
tasks.named("compileClientJava") { enabled = false }
tasks.named("processClientResources") { enabled = false }

dependencies {
    minecraft("com.mojang:minecraft:${sc.current.version}")
    mappings(ploceus.layeredMappings {
        mappings("net.ornithemc:feather-gen2:${sc.current.version}+build.${property("deps.feather_build")}:v2") {
            containsUnpick()
        }
    })
    modImplementation("net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
    modImplementation("net.ornithemc.osl-gen2:core:${property("deps.osl_core")}")
    // registers mod assets (textures, lang) as a resource pack, which 1.8.9 itself doesn't do; shipped inside the jar
    // like Fabric mods ship Fabric API modules, so wWaypoints runs on its own
    for (module in listOf("resource-loader", "entrypoints", "lifecycle-events", "executors", "text-components"))
        include(modImplementation("net.ornithemc.osl-gen2:$module:${property("deps.osl_" + module.replace('-', '_'))}")!!)
    include("net.ornithemc.osl-gen2:core:${property("deps.osl_core")}")
    // 1.8.9 predates Brigadier; wWaypoints' client commands are written for it, so it ships inside the jar
    include(implementation("com.mojang:brigadier:1.0.18")!!)

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    sourceCompatibility = requiredJava
    targetCompatibility = requiredJava
    toolchain.languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xmaxerrs", "5000"))
    options.release = requiredJava.majorVersion.toInt()
}

tasks.withType<AbstractArchiveTask>().configureEach {
    archiveVersion.set("")
}

// Dev-client tooling (LegacyDevHooks loads it only when present and -Dwwaypoints.devWorld is set)
tasks.named<Jar>("jar") {
    exclude("com/wwaypoints/legacy/dev/**")
}

tasks.test {
    useJUnitPlatform()
    filter {
        rootProject.file("legacy/excluded-test-methods.txt").readLines().map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { excludeTestsMatching(it) }
    }
    workingDir = rootProject.projectDir
}
