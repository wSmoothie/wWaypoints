import org.gradle.api.tasks.bundling.AbstractArchiveTask

plugins {
    id("dev.architectury.loom-no-remap")
    `maven-publish`
}

apply(from = rootProject.file("build.mixin-resources.gradle.kts"))
apply(from = rootProject.file("gradle/resource-pack-metadata.gradle.kts"))
apply(from = rootProject.file("gradle/development-tools.gradle.kts"))
apply(from = rootProject.file("gradle/native-render-test.gradle.kts"))
apply(from = rootProject.file("gradle/version-parity.gradle.kts"))
apply(from = rootProject.file("gradle/compatibility-cohorts.gradle.kts"))
apply(from = rootProject.file("gradle/shared-jar-references.gradle.kts"))

val compatibilityMinecraftRange = extra["compatibility.minecraftRange"] as String
val compatibilityArchiveVersion = extra["compatibility.archiveVersion"] as String
val compatibilityReleaseAnchor = extra["compatibility.releaseAnchor"] as Boolean

version = "${property("mod.version")}+${compatibilityArchiveVersion}"
group = property("mod.group") as String
base.archivesName = "${property("mod.name")} ${property("mod.version")} Forge $compatibilityArchiveVersion"

val clientSourceSet = sourceSets.create("client")
sourceSets.main { java.source(clientSourceSet.java); resources.source(clientSourceSet.resources) }

// No-remap Loom adds its Fabric bootstrap, but Forge already supplies the same
// MixinExtras classes in its native module. Loading both creates split packages.
configurations.configureEach {
    exclude(group = "io.github.llamalad7", module = "mixinextras-fabric")
}

repositories {
    maven("https://maven.minecraftforge.net/")
    maven("https://maven.fabricmc.net/")
}

val developmentMappings = layout.buildDirectory.file("development/official.tiny")
val prepareDevelopmentMappings = tasks.register("prepareDevelopmentMappings") {
    outputs.file(developmentMappings)
    doLast {
        developmentMappings.get().asFile.apply {
            parentFile.mkdirs()
            writeText("tiny\t2\t0\tofficial\n")
        }
    }
}

// Resolve the actual Architectury extension: Fabric Loom shares its API class
// name on the multi-loader buildscript classpath but does not expose Forge hooks.
val forgeLoomExtension = extensions.getByName("loom")
val forgePlatformExtension = forgeLoomExtension.javaClass.getMethod("getForge").invoke(forgeLoomExtension)
forgePlatformExtension.javaClass.getMethod("mixinConfigs", Array<String>::class.java)
    .invoke(forgePlatformExtension, arrayOf("wwaypoints.client.mixins.json") as Any)

loom {
    runConfigs.all {
        runDirectory = rootProject.file(providers.gradleProperty("wwaypointsParityRun").getOrElse("run/${sc.current.project}"))
        // Loom installs these services even for unobfuscated Forge; both need an identity mapping.
        for (service in listOf("naming", "mixinRemapper")) {
            vmArg("-Darchitectury.$service.sourceNamespace=official")
            vmArg("-Darchitectury.$service.mappingsPath=${developmentMappings.get().asFile.absolutePath}")
        }
    }
}
tasks.withType<JavaExec>().configureEach {
    if (name.startsWith("run")) {
        dependsOn(prepareDevelopmentMappings)
        doFirst {
            args("--mixin", "wwaypoints.client.mixins.json")
        }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${sc.current.version}")
    add("forge", "net.minecraftforge:forge:${sc.current.version}-${property("deps.forge")}")
    compileOnly("net.fabricmc:fabric-loader:0.19.3")
    compileOnly("io.github.llamalad7:mixinextras-common:0.5.4")
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8"; options.release = 25 }
tasks.withType<AbstractArchiveTask>().configureEach { archiveVersion.set("") }
tasks.named("compileJava") { dependsOn(tasks.named("stonecutterGenerateClient")) }
tasks.named("processResources") { dependsOn(tasks.named("stonecutterGenerateClient")) }
tasks.test { useJUnitPlatform(); workingDir = rootProject.projectDir }

tasks.processResources {
    exclude("fabric.mod.json", "quilt.mod.json", "META-INF/neoforge.mods.toml")
    val props = mapOf(
        "version" to project.property("mod.version"),
        "minecraft_version" to compatibilityMinecraftRange,
        "javafml_version" to (project.property("deps.forge") as String).substringBefore('.'),
        "forge_version" to project.property("deps.forge")
    )
    inputs.properties(props)
    filesMatching("META-INF/mods.toml") { expand(props) }
}

tasks.register<Copy>("buildAndCollect") {
    group = "build"
    onlyIf { compatibilityReleaseAnchor }
    dependsOn(tasks.named("jar"))
    from(tasks.named("jar"))
    into(rootProject.layout.buildDirectory.dir("cohorts"))
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            artifactId = property("mod.name") as String
            from(components["java"])
        }
    }
}
