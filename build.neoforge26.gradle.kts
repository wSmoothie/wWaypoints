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
base.archivesName = "${property("mod.name")} ${property("mod.version")} NeoForge $compatibilityArchiveVersion"

val requiredJava = JavaVersion.VERSION_25
val clientSourceSet = sourceSets.create("client")

sourceSets.main {
    java.source(clientSourceSet.java)
    resources.source(clientSourceSet.resources)
}

repositories {
    maven("https://maven.neoforged.net/releases/")
    maven("https://maven.fabricmc.net/")
}

configurations.configureEach {
    if (sc.current.parsed >= "26.3" && name.endsWith("compileClasspath", ignoreCase = true)) {
        // Keep configured Redirect annotations on the shared scalar ABI while
        // NeoForge supplies its newer Mixin implementation at runtime.
        resolutionStrategy.force("net.fabricmc:sponge-mixin:0.17.2+mixin.0.8.7")
    }
}

loom {
    mods {
        register("wwaypoints") {
            sourceSet(sourceSets.main.get())
        }
    }

    runConfigs.all {
        runDirectory = rootProject.file(providers.gradleProperty("wwaypointsParityRun").getOrElse("run/${sc.current.project}"))
		project.findProperty("wwaypoints.quickPlayWorld")?.toString()?.takeIf { it.isNotBlank() }?.let {
			programArgs("--quickPlaySingleplayer", it)
		}
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${sc.current.version}")
    add("neoForge", "net.neoforged:neoforge:${property("deps.neoforge")}")
    compileOnly("net.fabricmc:fabric-loader:0.19.3")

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

tasks.withType<AbstractArchiveTask>().configureEach {
    archiveVersion.set("")
}

tasks.named("compileJava") {
    dependsOn(tasks.named("stonecutterGenerateClient"))
}

tasks.named("processResources") {
    dependsOn(tasks.named("stonecutterGenerateClient"))
}

tasks.test {
    useJUnitPlatform()
    workingDir = rootProject.projectDir
}

apply(from = rootProject.file("gradle/neoforge-unit-tests.gradle.kts"))

tasks.processResources {
    exclude("fabric.mod.json", "quilt.mod.json", "META-INF/mods.toml")
    val props = mapOf(
        "mod_icon_key" to if (sc.current.parsed >= "26.2") "iconFile" else "logoFile",
        "version" to project.property("mod.version"),
        "minecraft_version" to compatibilityMinecraftRange,
        "java_version" to requiredJava.majorVersion,
        "javafml_version" to 4,
        "neoforge_version" to project.property("deps.neoforge")
    )
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") {
        expand(props)
    }
}

tasks.register<Copy>("buildAndCollect") {
    group = "build"
    description = "Builds this NeoForge jar and collects it at the repository root."
    dependsOn(tasks.named("jar"))
    onlyIf { compatibilityReleaseAnchor }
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
