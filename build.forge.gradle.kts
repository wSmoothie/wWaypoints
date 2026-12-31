import org.gradle.api.tasks.bundling.AbstractArchiveTask

plugins {
    id("dev.architectury.loom")
    `maven-publish`
}

apply(from = rootProject.file("build.mixin-resources.gradle.kts"))
apply(from = rootProject.file("gradle/resource-pack-metadata.gradle.kts"))
apply(from = rootProject.file("gradle/development-tools.gradle.kts"))
apply(from = rootProject.file("gradle/native-render-test.gradle.kts"))
apply(from = rootProject.file("gradle/version-parity.gradle.kts"))
apply(from = rootProject.file("gradle/forge-bootstrap.gradle.kts"))

// NeoForge 1.20.1 retains Forge's native packages and dependency mod ID.
val legacyNeoForge = project.name == "1.20.1-neoforge"
val forgeVersion = if (legacyNeoForge) property("deps.neoforge").toString().substringAfter('-')
    else property("deps.forge").toString()
val forgeCoordinate = if (legacyNeoForge) "net.neoforged:forge:${property("deps.neoforge")}" else
    "net.minecraftforge:forge:${sc.current.version}-$forgeVersion"

version = "${property("mod.version")}+mc${sc.current.version}"
group = property("mod.group") as String
base.archivesName = "${property("mod.name")} ${property("mod.version")} ${if (legacyNeoForge) "NeoForge" else "Forge"} ${sc.current.version}"

val requiredJava = if (sc.current.parsed >= "1.20.5") JavaVersion.VERSION_21 else JavaVersion.VERSION_17
val clientSourceSet = sourceSets.create("client")

sourceSets.main {
    java.source(clientSourceSet.java)
    resources.source(clientSourceSet.resources)
    if (sc.current.version == "1.20.3") {
        // Early Forge 49 discovers the mod's classes from its metadata directory.
        val mergedOutput = layout.buildDirectory.dir("sourceSets/main")
        output.setResourcesDir(mergedOutput)
        java.destinationDirectory.set(mergedOutput)
    }
}

repositories {
    if (legacyNeoForge) maven("https://maven.neoforged.net/releases/")
    maven("https://maven.minecraftforge.net/")
    maven("https://maven.fabricmc.net/")
}

// Fabric and Architectury Loom expose the same API class name on the shared
// buildscript classpath. Resolve Architectury's Forge-only API on the actual extension.
val forgeLoomExtension = extensions.getByName("loom")
val forgePlatformExtension = forgeLoomExtension.javaClass.getMethod("getForge").invoke(forgeLoomExtension)
forgePlatformExtension.javaClass.getMethod("mixinConfigs", Array<String>::class.java)
    .invoke(forgePlatformExtension, arrayOf("wwaypoints.client.mixins.json") as Any)

loom {
    if (sc.current.parsed < "1.21.5") {
        accessWidenerPath = rootProject.file("src/main/resources/wwaypoints.accesswidener")
    }
    runConfigs.all {
        runDirectory = rootProject.file(providers.gradleProperty("wwaypointsParityRun").getOrElse("run/${sc.current.project}"))
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${sc.current.version}")
    mappings(loom.officialMojangMappings())
    add("forge", forgeCoordinate)
    compileOnly("net.fabricmc:fabric-loader:0.18.2")
    compileOnly("io.github.llamalad7:mixinextras-common:0.5.4")

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    withSourcesJar()
    sourceCompatibility = requiredJava
    targetCompatibility = requiredJava
    toolchain.languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = requiredJava.majorVersion.toInt()
}

tasks.withType<AbstractArchiveTask>().configureEach { archiveVersion.set("") }
if (legacyNeoForge) {
    tasks.jar { manifest.attributes("WWaypoints-Loader" to "neoforge") }
}
tasks.named("compileJava") { dependsOn(tasks.named("stonecutterGenerateClient")) }
tasks.named("processResources") { dependsOn(tasks.named("stonecutterGenerateClient")) }
tasks.test { useJUnitPlatform(); workingDir = rootProject.projectDir }

tasks.processResources {
    exclude("fabric.mod.json", "quilt.mod.json", "META-INF/neoforge.mods.toml")
    if (sc.current.parsed < "1.21.6") {
        exclude("assets/wwaypoints/shaders/core/rendertype_item_entity_translucent_cull_nofog.fsh")
    }
    val props = mapOf(
        "version" to project.property("mod.version"),
        "minecraft_version" to sc.current.version,
        "javafml_version" to forgeVersion.substringBefore('.'),
        "forge_version" to forgeVersion
    )
    inputs.properties(props)
    filesMatching("META-INF/mods.toml") { expand(props) }
}

tasks.register<Copy>("buildAndCollect") {
    group = "build"
    description = "Builds this native Forge jar and collects it at the repository root."
    dependsOn(tasks.named("remapJar"))
    from(tasks.named("remapJar"))
    into(rootProject.layout.buildDirectory.dir("cohorts"))
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            artifactId = property("mod.name") as String
            artifact(tasks.named("remapJar"))
        }
    }
}
